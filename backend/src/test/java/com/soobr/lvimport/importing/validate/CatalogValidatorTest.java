package com.soobr.lvimport.importing.validate;

import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.CATEGORIES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;
import static com.soobr.lvimport.importing.report.IssueCode.DUPLICATE;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_BOOLEAN;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CHARACTERS;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CODE;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_ENUM;
import static com.soobr.lvimport.importing.report.IssueCode.MISSING_RECOMMENDED;
import static com.soobr.lvimport.importing.report.IssueCode.NOT_A_NUMBER;
import static com.soobr.lvimport.importing.report.IssueCode.OUT_OF_RANGE;
import static com.soobr.lvimport.importing.report.IssueCode.REQUIRED;
import static com.soobr.lvimport.importing.report.IssueCode.ROW_HIDDEN;
import static com.soobr.lvimport.importing.report.IssueCode.SHEET_MISSING;
import static com.soobr.lvimport.importing.report.IssueCode.TOO_LONG;
import static com.soobr.lvimport.importing.report.IssueCode.UNKNOWN_REFERENCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.soobr.lvimport.catalog.CatalogService.AreaTypeRow;
import com.soobr.lvimport.catalog.CatalogService.CategoryRow;
import com.soobr.lvimport.catalog.CatalogService.PerformanceTypeRow;
import com.soobr.lvimport.catalog.CleaningSchedule;
import com.soobr.lvimport.importing.parse.CatalogSheet;
import com.soobr.lvimport.importing.parse.RawCell;
import com.soobr.lvimport.importing.parse.RawCell.Blank;
import com.soobr.lvimport.importing.parse.RawCell.Bool;
import com.soobr.lvimport.importing.parse.RawCell.Num;
import com.soobr.lvimport.importing.parse.RawCell.Text;
import com.soobr.lvimport.importing.parse.RawRow;
import com.soobr.lvimport.importing.parse.RawWorkbook;
import com.soobr.lvimport.importing.report.Issue;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class CatalogValidatorTest {

	private final CatalogValidator validator = new CatalogValidator();

	// One valid row per sheet, in row 2 with the columns from A on. Each test changes it a little.
	private final Map<CatalogSheet, Map<String, RawCell>> rows = new EnumMap<>(Map.of(
			AREA_TYPES, cells("Name", new Text("Büro")),
			CATEGORIES, cells("Name", new Text("Boden"), "Code", new Text("BODEN"), "Sort Order", new Num(10, "10"),
					"Cleaning Area Type", new Text("Büro")),
			PERFORMANCE_TYPES, cells("Name", new Text("Staubsaugen"), "Cleaning Category", new Text("Boden"),
					"Cleaning Schedule", new Text("WEEKLY"), "Active", new Bool(true),
					"Estimated Duration Minutes", new Num(15, "15"))));

	private final Map<CatalogSheet, List<Map<String, RawCell>>> addedRows = new EnumMap<>(CatalogSheet.class);

	private final List<Issue> parserIssues = new ArrayList<>();

	@Test
	void aValidRowGivesItsValuesAndNoIssues() {
		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.areaTypes()).containsExactly(new AreaTypeRow("Büro"));
		assertThat(result.categories()).containsExactly(new CategoryRow("Boden", "BODEN", 10, "Büro"));
		assertThat(result.performanceTypes())
			.containsExactly(new PerformanceTypeRow("Staubsaugen", "Boden", CleaningSchedule.WEEKLY, true, 15));
	}

	@Test
	void valuesAreReadTheWayPeopleTypeThem() {
		set(CATEGORIES, "Name", new Text("  Boden  "));
		set(CATEGORIES, "Code", new Text("boden"));
		set(CATEGORIES, "Cleaning Area Type", new Text("BÜRO"));
		set(PERFORMANCE_TYPES, "Cleaning Category", new Text("boden"));
		set(PERFORMANCE_TYPES, "Cleaning Schedule", new Text("weekly"));
		set(PERFORMANCE_TYPES, "Active", new Text("ja"));
		set(PERFORMANCE_TYPES, "Estimated Duration Minutes", new Text("15"));

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).containsExactly(new CategoryRow("Boden", "BODEN", 10, "BÜRO"));
		assertThat(result.performanceTypes())
			.containsExactly(new PerformanceTypeRow("Staubsaugen", "boden", CleaningSchedule.WEEKLY, true, 15));
	}

	@Test
	void theParsersWarningsAreKept() {
		Issue hiddenRow = new Issue(ROW_HIDDEN, "Area Types", 2, null,
				"Row 2 is hidden in Excel but will be imported.");
		parserIssues.add(hiddenRow);

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(hiddenRow);
		assertThat(result.areaTypes()).hasSize(1);
	}

	@Test
	void aRequiredValueMustNotBeBlank() {
		set(PERFORMANCE_TYPES, "Cleaning Category", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(REQUIRED, "Performance Types", 2, "B", "\"Cleaning Category\" is required."));
		assertThat(result.performanceTypes()).isEmpty();
	}

	@Test
	void aLineBreakInATextIsAnError() {
		set(PERFORMANCE_TYPES, "Name", new Text("Staub\nsaugen"));

		assertThat(issues()).containsExactly(new Issue(INVALID_CHARACTERS, "Performance Types", 2, "A",
				"\"Name\" contains a line break or another hidden character. Type it on one line."));
	}

	@Test
	void aTextCanHave255CharactersButNotMore() {
		set(PERFORMANCE_TYPES, "Name", new Text("x".repeat(255)));
		assertThat(issues()).isEmpty();

		set(PERFORMANCE_TYPES, "Name", new Text("x".repeat(256)));
		assertThat(issues()).containsExactly(new Issue(TOO_LONG, "Performance Types", 2, "A",
				"\"Name\" has 256 characters. The limit is 255."));
	}

	@ParameterizedTest
	@ValueSource(strings = { "KÜCHE", "BODEN 2", "A_CODE_LONGER_THAN_20" })
	void aCodeHasAtMost20LettersDigitsOrUnderscores(String code) {
		set(CATEGORIES, "Code", new Text(code));

		assertThat(issues()).containsExactly(new Issue(INVALID_CODE, "Categories", 2, "B", "\"" + code
				+ "\" is not a valid code. Use up to 20 letters A to Z, digits or underscores, for example BODEN."));
	}

	@Test
	void aFractionIsRounded() {
		set(CATEGORIES, "Sort Order", new Num(2.5, "2.5"));
		set(PERFORMANCE_TYPES, "Estimated Duration Minutes", new Text("2.4"));

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).extracting(CategoryRow::sortOrder).containsExactly(3);
		assertThat(result.performanceTypes()).extracting(PerformanceTypeRow::estimatedDurationMinutes)
			.containsExactly(2);
	}

	@ParameterizedTest
	@MethodSource("notNumbers")
	void aDurationMustBeANumber(RawCell cell, String shown) {
		set(PERFORMANCE_TYPES, "Estimated Duration Minutes", cell);

		assertThat(issues()).containsExactly(new Issue(NOT_A_NUMBER, "Performance Types", 2, "E",
				"\"Estimated Duration Minutes\" must be a number, got \"" + shown + "\"."));
	}

	static Stream<Arguments> notNumbers() {
		return Stream.of(arguments(new Text("3 min"), "3 min"), arguments(new Text("3,5"), "3,5"),
				arguments(new Text("1.9.2026"), "1.9.2026"), arguments(new Text("NaN"), "NaN"),
				arguments(new Text("5d"), "5d"), arguments(new Bool(true), "TRUE"));
	}

	@Test
	void aNumberTooBigForTheDatabaseIsAnError() {
		set(CATEGORIES, "Sort Order", new Num(3e9, "3000000000"));

		assertThat(issues()).containsExactly(new Issue(OUT_OF_RANGE, "Categories", 2, "C",
				"\"Sort Order\" is out of range, got 3000000000."));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -5 })
	void aDurationMustBeMoreThanZero(int minutes) {
		set(PERFORMANCE_TYPES, "Estimated Duration Minutes", new Num(minutes, String.valueOf(minutes)));

		assertThat(issues()).containsExactly(new Issue(OUT_OF_RANGE, "Performance Types", 2, "E",
				"\"Estimated Duration Minutes\" must be greater than 0, got " + minutes + "."));
	}

	@ParameterizedTest
	@EnumSource(CleaningSchedule.class)
	void everyScheduleIsReadIgnoringCase(CleaningSchedule schedule) {
		set(PERFORMANCE_TYPES, "Cleaning Schedule", new Text(schedule.name().toLowerCase(Locale.ROOT)));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::cleaningSchedule)
			.containsExactly(schedule);
	}

	@Test
	void anUnknownScheduleIsAnError() {
		set(PERFORMANCE_TYPES, "Cleaning Schedule", new Text("2x pro Woche"));

		assertThat(issues()).containsExactly(new Issue(INVALID_ENUM, "Performance Types", 2, "C",
				"\"2x pro Woche\" is not a cleaning schedule. Allowed: DAILY, WEEKLY, BIWEEKLY, MONTHLY."));
	}

	@ParameterizedTest
	@CsvSource({ "TRUE, true", "false, false", "Yes, true", "no, false", "1, true", "0, false", "ja, true",
			"Nein, false", "WAHR, true", "falsch, false" })
	void activeUnderstandsYesAndNoInEnglishAndGerman(String text, boolean active) {
		set(PERFORMANCE_TYPES, "Active", new Text(text));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(active);
	}

	@Test
	void aBooleanCellIsReadAsItIs() {
		set(PERFORMANCE_TYPES, "Active", new Bool(false));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(false);
	}

	@Test
	void anUnknownActiveValueIsAnError() {
		set(PERFORMANCE_TYPES, "Active", new Text("vielleicht"));

		assertThat(issues()).containsExactly(new Issue(INVALID_BOOLEAN, "Performance Types", 2, "D",
				"\"Active\" must be TRUE or FALSE, got \"vielleicht\"."));
	}

	@Test
	void aBlankScheduleOrDurationGetsAWarning() {
		set(PERFORMANCE_TYPES, "Cleaning Schedule", new Blank());
		set(PERFORMANCE_TYPES, "Estimated Duration Minutes", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(MISSING_RECOMMENDED, "Performance Types", 2, "C",
						"\"Cleaning Schedule\" is empty. Without it, this task can't be planned."),
				new Issue(MISSING_RECOMMENDED, "Performance Types", 2, "E",
						"\"Estimated Duration Minutes\" is empty. Without it, this task can't be planned."));
		assertThat(result.performanceTypes()).hasSize(1);
	}

	@Test
	void aBlankActiveBecomesTrue() {
		set(PERFORMANCE_TYPES, "Active", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(true);
	}

	@Test
	void optionalColumnsCanBeLeftOut() {
		remove(CATEGORIES, "Code");
		remove(CATEGORIES, "Sort Order");
		remove(PERFORMANCE_TYPES, "Cleaning Schedule");
		remove(PERFORMANCE_TYPES, "Active");
		remove(PERFORMANCE_TYPES, "Estimated Duration Minutes");

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).containsExactly(new CategoryRow("Boden", null, null, "Büro"));
		assertThat(result.performanceTypes())
			.containsExactly(new PerformanceTypeRow("Staubsaugen", "Boden", null, true, null));
	}

	@Test
	void rowsAreNotCheckedWhenTheParserFindsAnError() {
		Issue missingSheet = new Issue(SHEET_MISSING, "Area Types", null, null, "Sheet \"Area Types\" not found.");
		parserIssues.add(missingSheet);
		rows.remove(AREA_TYPES);

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(missingSheet);
		assertThat(result.categories()).isEmpty();
	}

	@Test
	void aNameCanAppearOnlyOnceInEachSheetIgnoringCase() {
		addRow(AREA_TYPES, "Name", new Text("BÜRO"));
		addRow(CATEGORIES, "Name", new Text("boden"), "Code", new Text("FENSTER"));
		addRow(PERFORMANCE_TYPES, "Name", new Text("Staubsaugen"));

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(DUPLICATE, "Area Types", 3, "A", "\"BÜRO\" is already in row 2."),
				new Issue(DUPLICATE, "Categories", 3, "A", "\"boden\" is already in row 2."),
				new Issue(DUPLICATE, "Performance Types", 3, "A", "\"Staubsaugen\" is already in row 2."));
		assertThat(result.areaTypes()).hasSize(1);
		assertThat(result.categories()).hasSize(1);
		assertThat(result.performanceTypes()).hasSize(1);
	}

	@Test
	void aCodeCanAppearOnlyOnce() {
		addRow(CATEGORIES, "Name", new Text("Fenster"), "Code", new Text("boden"));

		assertThat(issues()).containsExactly(
				new Issue(DUPLICATE, "Categories", 3, "B", "\"BODEN\" is already in row 2."));
	}

	@Test
	void manyCategoriesCanBeWithoutACode() {
		set(CATEGORIES, "Code", new Blank());
		addRow(CATEGORIES, "Name", new Text("Fenster"));

		assertThat(issues()).isEmpty();
	}

	@Test
	void anUnknownReferenceIsAnError() {
		set(CATEGORIES, "Cleaning Area Type", new Text("Küche"));
		set(PERFORMANCE_TYPES, "Cleaning Category", new Text("Fenster"));

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(UNKNOWN_REFERENCE, "Categories", 2, "D", "\"Küche\" is not on the sheet \"Area Types\"."),
				new Issue(UNKNOWN_REFERENCE, "Performance Types", 2, "B",
						"\"Fenster\" is not on the sheet \"Categories\"."));
		assertThat(result.categories()).isEmpty();
		assertThat(result.performanceTypes()).isEmpty();
	}

	// The error shows once, on its own row, and not again on every row that refers to it.
	@Test
	void aRowWithAnErrorCanStillBeReferenced() {
		set(CATEGORIES, "Code", new Text("KÜCHE"));

		assertThat(issues()).extracting(Issue::code).containsExactly(INVALID_CODE);
	}

	private void set(CatalogSheet sheet, String column, RawCell cell) {
		rows.get(sheet).put(column, cell);
	}

	private void remove(CatalogSheet sheet, String column) {
		rows.get(sheet).remove(column);
	}

	// A copy of the sheet's first row with some values changed, added below the others.
	private void addRow(CatalogSheet sheet, Object... columnsAndCells) {
		Map<String, RawCell> row = new LinkedHashMap<>(rows.get(sheet));
		row.putAll(cells(columnsAndCells));
		addedRows.computeIfAbsent(sheet, _ -> new ArrayList<>()).add(row);
	}

	private List<Issue> issues() {
		return validate().issues();
	}

	private ValidationResult validate() {
		Map<CatalogSheet, List<RawRow>> rowsBySheet = new EnumMap<>(CatalogSheet.class);
		rows.forEach((sheet, first) -> {
			List<RawRow> sheetRows = new ArrayList<>(List.of(new RawRow(2, first, letters(first))));
			for (Map<String, RawCell> cells : addedRows.getOrDefault(sheet, List.of())) {
				sheetRows.add(new RawRow(sheetRows.size() + 2, cells, letters(cells)));
			}
			rowsBySheet.put(sheet, sheetRows);
		});
		return validator.validate(new RawWorkbook(rowsBySheet, parserIssues));
	}

	private static Map<String, String> letters(Map<String, RawCell> cells) {
		Map<String, String> letters = new HashMap<>();
		for (String column : cells.keySet()) {
			letters.put(column, String.valueOf((char) ('A' + letters.size())));
		}
		return letters;
	}

	private static Map<String, RawCell> cells(Object... columnsAndCells) {
		Map<String, RawCell> cells = new LinkedHashMap<>();
		for (int i = 0; i < columnsAndCells.length; i += 2) {
			cells.put((String) columnsAndCells[i], (RawCell) columnsAndCells[i + 1]);
		}
		return cells;
	}

}
