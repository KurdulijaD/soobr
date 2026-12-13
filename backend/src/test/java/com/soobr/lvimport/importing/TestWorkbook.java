package com.soobr.lvimport.importing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Builds an .xlsx in memory: {@code workbook().sheet("Area Types", row("Name"), row("Büro")).bytes()}. */
public final class TestWorkbook {

	private final XSSFWorkbook workbook = new XSSFWorkbook();

	private CellStyle dateStyle;

	private TestWorkbook() {
	}

	public static TestWorkbook workbook() {
		return new TestWorkbook();
	}

	public static Object[] row(Object... cells) {
		return cells;
	}

	public static Formula formula(String expression) {
		return new Formula(expression);
	}

	public TestWorkbook sheet(String name, Object[]... rows) {
		Sheet sheet = workbook.createSheet(name);
		for (int r = 0; r < rows.length; r++) {
			Row row = sheet.createRow(r);
			for (int c = 0; c < rows[r].length; c++) {
				switch (rows[r][c]) {
					case null -> {
						// a blank cell
					}
					case String text -> row.createCell(c).setCellValue(text);
					case Number number -> row.createCell(c).setCellValue(number.doubleValue());
					case Boolean bool -> row.createCell(c).setCellValue(bool);
					case Formula formula -> row.createCell(c).setCellFormula(formula.expression());
					case LocalDate date -> {
						Cell cell = row.createCell(c);
						cell.setCellValue(date);
						cell.setCellStyle(dateStyle());
					}
					default -> throw new IllegalArgumentException("Unsupported cell value: " + rows[r][c]);
				}
			}
		}
		return this;
	}

	// For what rows can't express: hidden rows, merged cells, formatting.
	public TestWorkbook edit(Consumer<XSSFWorkbook> change) {
		change.accept(workbook);
		return this;
	}

	public byte[] bytes() {
		try (workbook; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			// Stores each formula's result in the file, as Excel does when it saves.
			workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
			workbook.write(out);
			return out.toByteArray();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	// Dates as people in Switzerland write them: 1.9.2026.
	private CellStyle dateStyle() {
		if (dateStyle == null) {
			dateStyle = workbook.createCellStyle();
			dateStyle.setDataFormat(workbook.createDataFormat().getFormat("d.m.yyyy"));
		}
		return dateStyle;
	}

	public record Formula(String expression) {
	}

}
