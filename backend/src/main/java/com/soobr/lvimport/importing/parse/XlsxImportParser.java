package com.soobr.lvimport.importing.parse;

import static com.soobr.lvimport.importing.report.IssueCode.COLUMN_DUPLICATE;
import static com.soobr.lvimport.importing.report.IssueCode.COLUMN_IGNORED;
import static com.soobr.lvimport.importing.report.IssueCode.COLUMN_MISSING;
import static com.soobr.lvimport.importing.report.IssueCode.FILE_EMPTY;
import static com.soobr.lvimport.importing.report.IssueCode.FILE_TOO_LARGE;
import static com.soobr.lvimport.importing.report.IssueCode.FILE_UNREADABLE;
import static com.soobr.lvimport.importing.report.IssueCode.MERGED_CELLS;
import static com.soobr.lvimport.importing.report.IssueCode.NO_DATA;
import static com.soobr.lvimport.importing.report.IssueCode.ROW_HIDDEN;
import static com.soobr.lvimport.importing.report.IssueCode.SHEET_IGNORED;
import static com.soobr.lvimport.importing.report.IssueCode.SHEET_MISSING;
import static com.soobr.lvimport.importing.report.IssueCode.TOO_MANY_ROWS;
import static com.soobr.lvimport.importing.report.IssueCode.UNSUPPORTED_FORMAT;

import com.soobr.lvimport.catalog.TextNormalizer;
import com.soobr.lvimport.importing.parse.CatalogSheet.Column;
import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.IssueCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.zip.ZipInputStream;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

@Component
public class XlsxImportParser {

	static final int MAX_DATA_ROWS = 5_000;

	// POI builds the whole workbook in memory, which can take 30 times its unzipped size.
	// A file at the row limit unzips to about 6 MB.
	static final long MAX_UNZIPPED_BYTES = 20L * 1024 * 1024;

	public RawWorkbook parse(byte[] file) {
		if (file.length == 0) {
			return unreadable(FILE_EMPTY, "The file is empty.");
		}
		FileMagic format = FileMagic.valueOf(file);
		// Old .xls files and password-protected .xlsx files are both OLE2 files.
		if (format == FileMagic.OLE2) {
			return unreadable(UNSUPPORTED_FORMAT, "This is an old Excel file (.xls) or a password-protected workbook. "
					+ "Save it as .xlsx without a password and upload it again.");
		}
		if (format != FileMagic.OOXML) {
			return unreadable(UNSUPPORTED_FORMAT, "This is not an Excel file. Upload an .xlsx file.");
		}

		Workbook workbook;
		try {
			if (unzippedSize(file) > MAX_UNZIPPED_BYTES) {
				return unreadable(FILE_TOO_LARGE,
						"The file holds too much data. A sheet can have at most " + MAX_DATA_ROWS + " rows.");
			}
			workbook = new XSSFWorkbook(new ByteArrayInputStream(file));
		}
		catch (IOException | RuntimeException e) {
			return unreadable(FILE_UNREADABLE, "The file can't be opened as an Excel workbook. It may be damaged: "
					+ "open it in Excel, save it again and upload it again.");
		}

		try (workbook) {
			return read(workbook);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// skip() unzips and throws the bytes away, so measuring needs no memory and stops one byte past the limit.
	private static long unzippedSize(byte[] file) throws IOException {
		long size = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
			while (size <= MAX_UNZIPPED_BYTES && zip.getNextEntry() != null) {
				size += zip.skip(MAX_UNZIPPED_BYTES + 1 - size);
			}
		}
		return size;
	}

	private static RawWorkbook read(Workbook workbook) {
		DataFormatter formatter = new DataFormatter(Locale.ROOT);
		List<Issue> issues = new ArrayList<>();
		Map<CatalogSheet, List<RawRow>> rowsBySheet = new EnumMap<>(CatalogSheet.class);
		List<String> sheetNames = new ArrayList<>();
		for (Sheet sheet : workbook) {
			sheetNames.add(sheet.getSheetName());
			// A second sheet with the same name is ignored.
			Optional<CatalogSheet> catalogSheet = CatalogSheet.named(sheet.getSheetName())
				.filter(found -> !rowsBySheet.containsKey(found));
			if (catalogSheet.isPresent()) {
				rowsBySheet.put(catalogSheet.get(), rows(catalogSheet.get(), sheet, formatter, issues));
			}
			else {
				issues.add(new Issue(SHEET_IGNORED, sheet.getSheetName(), null, null,
						"Sheet \"" + sheet.getSheetName() + "\" was ignored."));
			}
		}
		for (CatalogSheet expected : CatalogSheet.values()) {
			if (!rowsBySheet.containsKey(expected)) {
				issues.add(new Issue(SHEET_MISSING, expected.getSheetName(), null, null,
						"Sheet \"" + expected.getSheetName() + "\" not found. Sheets in this file: "
								+ String.join(", ", sheetNames) + "."));
			}
		}
		if (rowsBySheet.size() == CatalogSheet.values().length
				&& rowsBySheet.values().stream().allMatch(List::isEmpty)) {
			issues.add(new Issue(NO_DATA, null, null, null, "The file contains no data rows."));
		}
		return new RawWorkbook(rowsBySheet, issues);
	}

	private static List<RawRow> rows(CatalogSheet catalogSheet, Sheet sheet, DataFormatter formatter,
			List<Issue> issues) {
		String sheetName = catalogSheet.getSheetName();
		Map<String, Integer> columns = columns(catalogSheet, sheet.getRow(0), formatter, issues);
		Map<String, String> columnLetters = columns.entrySet()
			.stream()
			.collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
					column -> CellReference.convertNumToColString(column.getValue())));
		for (CellRangeAddress merged : sheet.getMergedRegions()) {
			// Only the first cell of a merged range holds the value; the others read as blank.
			if (merged.getLastRow() > 0) {
				issues.add(issueAt(MERGED_CELLS, sheetName, merged.getFirstRow(), merged.getFirstColumn(),
						"Cells " + merged.formatAsString() + " are merged. Unmerge them and fill in every cell."));
			}
		}
		List<RawRow> rows = new ArrayList<>();
		for (int r = 1; r <= sheet.getLastRowNum(); r++) {
			Row row = sheet.getRow(r);
			if (row == null) {
				continue;
			}
			Map<String, RawCell> cells = new HashMap<>();
			columns.forEach((column, index) -> cells.put(column, cell(row.getCell(index), formatter)));
			if (cells.values().stream().allMatch(RawCell.Blank.class::isInstance)) {
				continue;
			}
			if (rows.size() == MAX_DATA_ROWS) {
				issues.add(new Issue(TOO_MANY_ROWS, sheetName, null, null, "More than " + MAX_DATA_ROWS
						+ " rows. Split the file: a sheet can have at most " + MAX_DATA_ROWS + " rows."));
				break;
			}
			int excelRow = r + 1;
			if (row.getZeroHeight()) {
				issues.add(new Issue(ROW_HIDDEN, sheetName, excelRow, null,
						"Row " + excelRow + " is hidden in Excel but will be imported."));
			}
			rows.add(new RawRow(excelRow, cells, columnLetters));
		}
		return rows;
	}

	// Row 1 holds the column names, in any order. Case and extra spaces don't matter.
	private static Map<String, Integer> columns(CatalogSheet catalogSheet, Row header, DataFormatter formatter,
			List<Issue> issues) {
		String sheetName = catalogSheet.getSheetName();
		Map<String, Integer> columns = new HashMap<>();
		if (header != null) {
			for (Cell cell : header) {
				String text = TextNormalizer.clean(formatter.formatCellValue(cell));
				if (text.isEmpty()) {
					continue;
				}
				String name = catalogSheet.column(text).map(Column::name).orElse(null);
				if (name == null) {
					issues.add(issueAt(COLUMN_IGNORED, sheetName, 0, cell.getColumnIndex(),
							"Column \"" + text + "\" was ignored."));
				}
				else if (columns.containsKey(name)) {
					CellAddress first = new CellAddress(0, columns.get(name));
					issues.add(issueAt(COLUMN_DUPLICATE, sheetName, 0, cell.getColumnIndex(), "Column \"" + name
							+ "\" appears twice (" + first.formatAsString() + " and "
							+ cell.getAddress().formatAsString() + ")."));
				}
				else {
					columns.put(name, cell.getColumnIndex());
				}
			}
		}
		for (Column column : catalogSheet.getColumns()) {
			if (column.required() && !columns.containsKey(column.name())) {
				issues.add(new Issue(COLUMN_MISSING, sheetName, null, null,
						sheetName + ": column \"" + column.name() + "\" is missing."));
			}
		}
		return columns;
	}

	private static RawCell cell(Cell cell, DataFormatter formatter) {
		if (cell == null) {
			return new RawCell.Blank();
		}
		CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
		return switch (type) {
			case STRING -> text(cell.getStringCellValue());
			case NUMERIC -> DateUtil.isCellDateFormatted(cell) ? new RawCell.Text(formatter.formatCellValue(cell))
					: new RawCell.Num(cell.getNumericCellValue(), formatter.formatCellValue(cell));
			case BOOLEAN -> new RawCell.Bool(cell.getBooleanCellValue());
			case ERROR -> new RawCell.Text(formatter.formatCellValue(cell));
			default -> new RawCell.Blank();
		};
	}

	private static RawCell text(String value) {
		return TextNormalizer.clean(value).isEmpty() ? new RawCell.Blank() : new RawCell.Text(value);
	}

	private static Issue issueAt(IssueCode code, String sheetName, int rowIndex, int columnIndex, String message) {
		return new Issue(code, sheetName, rowIndex + 1, CellReference.convertNumToColString(columnIndex), message);
	}

	private static RawWorkbook unreadable(IssueCode code, String message) {
		return RawWorkbook.unreadable(new Issue(code, null, null, null, message));
	}

}
