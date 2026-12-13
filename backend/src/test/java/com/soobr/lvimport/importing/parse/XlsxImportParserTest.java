package com.soobr.lvimport.importing.parse;

import static com.soobr.lvimport.importing.TestWorkbook.formula;
import static com.soobr.lvimport.importing.TestWorkbook.row;
import static com.soobr.lvimport.importing.TestWorkbook.workbook;
import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;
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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;

import com.soobr.lvimport.importing.parse.RawCell.Blank;
import com.soobr.lvimport.importing.parse.RawCell.Bool;
import com.soobr.lvimport.importing.parse.RawCell.Num;
import com.soobr.lvimport.importing.parse.RawCell.Text;
import com.soobr.lvimport.importing.report.Issue;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.junit.jupiter.api.Test;

class XlsxImportParserTest {

	private final XlsxImportParser parser = new XlsxImportParser();

	@Test
	void cellsAreReadWithTheirType() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row("Büro"))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Boden", "Büro"))
			.sheet("Performance Types",
					row("Name", "Cleaning Category", "Cleaning Schedule", "Active", "Estimated Duration Minutes"),
					row("  Staubsaugen ", "Boden", "   ", false, 3.0))
			.bytes());

		assertThat(workbook.issues()).isEmpty();
		assertThat(workbook.rows(PERFORMANCE_TYPES).getFirst().cells()).containsOnly(
				entry("Name", new Text("  Staubsaugen ")),
				entry("Cleaning Category", new Text("Boden")),
				entry("Cleaning Schedule", new Blank()),
				entry("Active", new Bool(false)),
				entry("Estimated Duration Minutes", new Num(3, "3")));
	}

	@Test
	void aFormulaIsReadByItsSavedResult() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row(formula("\"Bü\"&\"ro\"")))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Boden", "Büro"))
			.sheet("Performance Types", row("Name", "Cleaning Category", "Estimated Duration Minutes"),
					row("Staubsaugen", "Boden", formula("10+5")),
					row("Fenster putzen", "Boden", formula("1/0")))
			.bytes());

		assertThat(workbook.rows(AREA_TYPES).getFirst().cell("Name")).isEqualTo(new Text("Büro"));
		assertThat(workbook.rows(PERFORMANCE_TYPES)).extracting(row -> row.cell("Estimated Duration Minutes"))
			.containsExactly(new Num(15, "15"), new Text("#DIV/0!"));
	}

	@Test
	void aDateIsReadAsExcelShowsIt() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row(LocalDate.of(2026, 9, 1)))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.bytes());

		assertThat(workbook.rows(AREA_TYPES).getFirst().cell("Name")).isEqualTo(new Text("1.9.2026"));
	}

	@Test
	void sheetsAndColumnsAreFoundByNameInAnyOrderAndCase() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("performance types", row(" cleaning CATEGORY ", "NAME"), row("Boden", "Staubsaugen"))
			.sheet("CATEGORIES", row("Cleaning Area Type", "Name"), row("Büro", "Boden"))
			.sheet("Area Types", row("Name"), row("Büro"))
			.bytes());

		assertThat(workbook.issues()).isEmpty();
		assertThat(workbook.rows(PERFORMANCE_TYPES).getFirst().cells()).containsOnly(
				entry("Name", new Text("Staubsaugen")), entry("Cleaning Category", new Text("Boden")));
		assertThat(workbook.rows(PERFORMANCE_TYPES).getFirst().columnLetters())
			.containsOnly(entry("Cleaning Category", "A"), entry("Name", "B"));
	}

	@Test
	void rowsThatOnlyCarryFormattingAreSkipped() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row("Büro"), row(), row("Küche"))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.edit(excel -> {
				CellStyle yellow = excel.createCellStyle();
				yellow.setFillForegroundColor(IndexedColors.YELLOW.getIndex());
				yellow.setFillPattern(FillPatternType.SOLID_FOREGROUND);
				Sheet sheet = excel.getSheet("Area Types");
				for (int r = 4; r < 100; r++) {
					sheet.createRow(r).createCell(0).setCellStyle(yellow);
				}
			})
			.bytes());

		assertThat(workbook.issues()).isEmpty();
		assertThat(workbook.rows(AREA_TYPES)).extracting(RawRow::excelRow).containsExactly(2, 4);
	}

	@Test
	void aHiddenRowIsReadWithAWarning() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row("Büro"), row("Küche"))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.edit(excel -> excel.getSheet("Area Types").getRow(2).setZeroHeight(true))
			.bytes());

		assertThat(workbook.rows(AREA_TYPES)).extracting(RawRow::excelRow).containsExactly(2, 3);
		assertThat(workbook.issues()).containsExactly(new Issue(ROW_HIDDEN, "Area Types", 3, null,
				"Row 3 is hidden in Excel but will be imported."));
	}

	@Test
	void aMissingSheetOrColumnIsAnError() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row("Büro"))
			.sheet("Performance Types", row("Name"), row("Staubsaugen"))
			.bytes());

		assertThat(workbook.errors()).extracting(Issue::code, Issue::message).containsExactly(
				tuple(COLUMN_MISSING, "Performance Types: column \"Cleaning Category\" is missing."),
				tuple(SHEET_MISSING,
						"Sheet \"Categories\" not found. Sheets in this file: Area Types, Performance Types."));
	}

	@Test
	void anExtraSheetOrColumnIsIgnoredWithAWarning() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name", "Bemerkung"), row("Büro", "2. Stock"))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.sheet("Notizen", row("Bis Freitag fertig"))
			.bytes());

		assertThat(workbook.issues()).containsExactly(
				new Issue(COLUMN_IGNORED, "Area Types", 1, "B", "Column \"Bemerkung\" was ignored."),
				new Issue(SHEET_IGNORED, "Notizen", null, null, "Sheet \"Notizen\" was ignored."));
		assertThat(workbook.rows(AREA_TYPES).getFirst().cells()).containsOnlyKeys("Name");
	}

	@Test
	void aColumnTwiceIsAnError() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name", "name"), row("Büro", "Küche"))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.bytes());

		assertThat(workbook.issues()).containsExactly(new Issue(COLUMN_DUPLICATE, "Area Types", 1, "B",
				"Column \"Name\" appears twice (A1 and B1)."));
	}

	@Test
	void mergedCellsInTheDataAreAnError() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"), row("Büro"))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Boden", "Büro"), row("Fenster", null))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.edit(excel -> excel.getSheet("Categories").addMergedRegion(CellRangeAddress.valueOf("B2:B3")))
			.bytes());

		assertThat(workbook.issues()).containsExactly(new Issue(MERGED_CELLS, "Categories", 2, "B",
				"Cells B2:B3 are merged. Unmerge them and fill in every cell."));
	}

	@Test
	void moreRowsThanTheLimitIsAnError() {
		Object[][] areaTypes = new Object[XlsxImportParser.MAX_DATA_ROWS + 2][];
		areaTypes[0] = row("Name");
		for (int r = 1; r < areaTypes.length; r++) {
			areaTypes[r] = row("Raum " + r);
		}

		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", areaTypes)
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.bytes());

		assertThat(workbook.issues()).extracting(Issue::code).containsExactly(TOO_MANY_ROWS);
		assertThat(workbook.rows(AREA_TYPES)).hasSize(XlsxImportParser.MAX_DATA_ROWS);
	}

	@Test
	void aFileWithoutDataRowsIsAnError() {
		RawWorkbook workbook = parser.parse(workbook()
			.sheet("Area Types", row("Name"))
			.sheet("Categories", row("Name", "Cleaning Area Type"))
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.bytes());

		assertThat(workbook.issues())
			.containsExactly(new Issue(NO_DATA, null, null, null, "The file contains no data rows."));
	}

	@Test
	void aFileThatIsNotAnXlsxIsAnError() throws IOException {
		byte[] xlsx = workbook().sheet("Area Types", row("Name"), row("Büro")).bytes();

		assertThat(parser.parse(new byte[0]).issues()).extracting(Issue::code).containsExactly(FILE_EMPTY);
		assertThat(parser.parse("name\nBüro".getBytes(StandardCharsets.UTF_8)).issues()).extracting(Issue::code)
			.containsExactly(UNSUPPORTED_FORMAT);
		assertThat(parser.parse(oldExcelFile()).issues()).extracting(Issue::code, Issue::message)
			.containsExactly(tuple(UNSUPPORTED_FORMAT, "This is an old Excel file (.xls) or a password-protected "
					+ "workbook. Save it as .xlsx without a password and upload it again."));
		assertThat(parser.parse(Arrays.copyOf(xlsx, 100)).issues()).extracting(Issue::code)
			.containsExactly(FILE_UNREADABLE);
	}

	@Test
	void aFileThatUnzipsToMoreThanTheLimitIsAnError() throws IOException {
		// Each entry is under the limit; only together are they too large.
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(file)) {
			byte[] megabyte = new byte[1024 * 1024];
			for (int sheet = 1; sheet <= 3; sheet++) {
				zip.putNextEntry(new ZipEntry("xl/worksheets/sheet" + sheet + ".xml"));
				for (long size = 0; size <= XlsxImportParser.MAX_UNZIPPED_BYTES / 3; size += megabyte.length) {
					zip.write(megabyte);
				}
			}
		}

		assertThat(parser.parse(file.toByteArray()).issues()).extracting(Issue::code).containsExactly(FILE_TOO_LARGE);
	}

	private static byte[] oldExcelFile() throws IOException {
		try (HSSFWorkbook xls = new HSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			xls.createSheet("Area Types");
			xls.write(out);
			return out.toByteArray();
		}
	}

}
