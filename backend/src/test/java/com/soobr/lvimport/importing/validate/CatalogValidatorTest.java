package com.soobr.lvimport.importing.validate;

import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.CATEGORIES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_BOOLEAN;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CHARACTERS;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CODE;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_ENUM;
import static com.soobr.lvimport.importing.report.IssueCode.MISSING_RECOMMENDED;
import static com.soobr.lvimport.importing.report.IssueCode.NOT_A_NUMBER;
import static com.soobr.lvimport.importing.report.IssueCode.OUT_OF_RANGE;
import static com.soobr.lvimport.importing.report.IssueCode.REQUIRED;
import static com.soobr.lvimport.importing.report.IssueCode.SHEET_MISSING;
import static com.soobr.lvimport.importing.report.IssueCode.TOO_LONG;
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
			AREA_TYPES, cells("name", new Text("Büro")),
			CATEGORIES, cells("name", new Text("Boden"), "code", new Text("BODEN"), "sort_order", new Num(10, "10"),
					"cleaning_area_type", new Text("Büro")),
			PERFORMANCE_TYPES, cells("name", new Text("Staubsaugen"), "cleaning_category", new Text("Boden"),
					"cleaning_schedule", new Text("WEEKLY"), "active", new Bool(true),
					"estimated_duration_minutes", new Num(15, "15"))));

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
		set(CATEGORIES, "name", new Text("  Boden  "));
		set(CATEGORIES, "code", new Text("boden"));
		set(PERFORMANCE_TYPES, "cleaning_schedule", new Text("weekly"));
		set(PERFORMANCE_TYPES, "active", new Text("ja"));
		set(PERFORMANCE_TYPES, "estimated_duration_minutes", new Text("15"));

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).containsExactly(new CategoryRow("Boden", "BODEN", 10, "Büro"));
		assertThat(result.performanceTypes())
			.containsExactly(new PerformanceTypeRow("Staubsaugen", "Boden", CleaningSchedule.WEEKLY, true, 15));
	}

	@Test
	void theParsersIssuesAreKept() {
		Issue missingSheet = new Issue(SHEET_MISSING, "Categories", null, null, "Sheet \"Categories\" not found.");

		ValidationResult result = validator.validate(new RawWorkbook(Map.of(), List.of(missingSheet)));

		assertThat(result.errors()).containsExactly(missingSheet);
	}

	@Test
	void aRequiredValueMustNotBeBlank() {
		set(PERFORMANCE_TYPES, "cleaning_category", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(REQUIRED, "Performance Types", 2, "B", "\"cleaning_category\" is required."));
		assertThat(result.performanceTypes()).isEmpty();
	}

	@Test
	void aLineBreakInATextIsAnError() {
		set(PERFORMANCE_TYPES, "name", new Text("Staub\nsaugen"));

		assertThat(issues()).containsExactly(new Issue(INVALID_CHARACTERS, "Performance Types", 2, "A",
				"\"name\" contains a line break or another hidden character. Type it on one line."));
	}

	@Test
	void aTextCanHave255CharactersButNotMore() {
		set(PERFORMANCE_TYPES, "name", new Text("x".repeat(255)));
		assertThat(issues()).isEmpty();

		set(PERFORMANCE_TYPES, "name", new Text("x".repeat(256)));
		assertThat(issues()).containsExactly(new Issue(TOO_LONG, "Performance Types", 2, "A",
				"\"name\" has 256 characters. The limit is 255."));
	}

	@ParameterizedTest
	@ValueSource(strings = { "KÜCHE", "BODEN 2", "A_CODE_LONGER_THAN_20" })
	void aCodeHasAtMost20LettersDigitsOrUnderscores(String code) {
		set(CATEGORIES, "code", new Text(code));

		assertThat(issues()).containsExactly(new Issue(INVALID_CODE, "Categories", 2, "B", "\"" + code
				+ "\" is not a valid code. Use up to 20 letters A to Z, digits or underscores, for example BODEN."));
	}

	@Test
	void aFractionIsRounded() {
		set(CATEGORIES, "sort_order", new Num(2.5, "2.5"));
		set(PERFORMANCE_TYPES, "estimated_duration_minutes", new Text("2.4"));

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).extracting(CategoryRow::sortOrder).containsExactly(3);
		assertThat(result.performanceTypes()).extracting(PerformanceTypeRow::estimatedDurationMinutes)
			.containsExactly(2);
	}

	@ParameterizedTest
	@MethodSource("notNumbers")
	void aDurationMustBeANumber(RawCell cell, String shown) {
		set(PERFORMANCE_TYPES, "estimated_duration_minutes", cell);

		assertThat(issues()).containsExactly(new Issue(NOT_A_NUMBER, "Performance Types", 2, "E",
				"\"estimated_duration_minutes\" must be a number, got \"" + shown + "\"."));
	}

	static Stream<Arguments> notNumbers() {
		return Stream.of(arguments(new Text("3 min"), "3 min"), arguments(new Text("3,5"), "3,5"),
				arguments(new Text("1.9.2026"), "1.9.2026"), arguments(new Bool(true), "TRUE"));
	}

	@Test
	void aNumberTooBigForTheDatabaseIsAnError() {
		set(CATEGORIES, "sort_order", new Num(3e9, "3000000000"));

		assertThat(issues()).containsExactly(new Issue(OUT_OF_RANGE, "Categories", 2, "C",
				"\"sort_order\" is out of range, got 3000000000."));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -5 })
	void aDurationMustBeMoreThanZero(int minutes) {
		set(PERFORMANCE_TYPES, "estimated_duration_minutes", new Num(minutes, String.valueOf(minutes)));

		assertThat(issues()).containsExactly(new Issue(OUT_OF_RANGE, "Performance Types", 2, "E",
				"\"estimated_duration_minutes\" must be greater than 0, got " + minutes + "."));
	}

	@ParameterizedTest
	@EnumSource(CleaningSchedule.class)
	void everyScheduleIsReadIgnoringCase(CleaningSchedule schedule) {
		set(PERFORMANCE_TYPES, "cleaning_schedule", new Text(schedule.name().toLowerCase(Locale.ROOT)));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::cleaningSchedule)
			.containsExactly(schedule);
	}

	@Test
	void anUnknownScheduleIsAnError() {
		set(PERFORMANCE_TYPES, "cleaning_schedule", new Text("2x pro Woche"));

		assertThat(issues()).containsExactly(new Issue(INVALID_ENUM, "Performance Types", 2, "C",
				"\"2x pro Woche\" is not a cleaning schedule. Allowed: DAILY, WEEKLY, BIWEEKLY, MONTHLY."));
	}

	@ParameterizedTest
	@CsvSource({ "TRUE, true", "false, false", "Yes, true", "no, false", "1, true", "0, false", "ja, true",
			"Nein, false", "WAHR, true", "falsch, false" })
	void activeUnderstandsYesAndNoInEnglishAndGerman(String text, boolean active) {
		set(PERFORMANCE_TYPES, "active", new Text(text));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(active);
	}

	@Test
	void aBooleanCellIsReadAsItIs() {
		set(PERFORMANCE_TYPES, "active", new Bool(false));

		assertThat(validate().performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(false);
	}

	@Test
	void anUnknownActiveValueIsAnError() {
		set(PERFORMANCE_TYPES, "active", new Text("vielleicht"));

		assertThat(issues()).containsExactly(new Issue(INVALID_BOOLEAN, "Performance Types", 2, "D",
				"\"active\" must be TRUE or FALSE, got \"vielleicht\"."));
	}

	@Test
	void aBlankScheduleOrDurationGetsAWarning() {
		set(PERFORMANCE_TYPES, "cleaning_schedule", new Blank());
		set(PERFORMANCE_TYPES, "estimated_duration_minutes", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).containsExactly(
				new Issue(MISSING_RECOMMENDED, "Performance Types", 2, "C",
						"\"cleaning_schedule\" is empty. Without it, this task can't be planned."),
				new Issue(MISSING_RECOMMENDED, "Performance Types", 2, "E",
						"\"estimated_duration_minutes\" is empty. Without it, this task can't be planned."));
		assertThat(result.performanceTypes()).hasSize(1);
	}

	@Test
	void aBlankActiveBecomesTrue() {
		set(PERFORMANCE_TYPES, "active", new Blank());

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.performanceTypes()).extracting(PerformanceTypeRow::active).containsExactly(true);
	}

	@Test
	void optionalColumnsCanBeLeftOut() {
		remove(CATEGORIES, "code");
		remove(CATEGORIES, "sort_order");
		remove(PERFORMANCE_TYPES, "cleaning_schedule");
		remove(PERFORMANCE_TYPES, "active");
		remove(PERFORMANCE_TYPES, "estimated_duration_minutes");

		ValidationResult result = validate();

		assertThat(result.issues()).isEmpty();
		assertThat(result.categories()).containsExactly(new CategoryRow("Boden", null, null, "Büro"));
		assertThat(result.performanceTypes())
			.containsExactly(new PerformanceTypeRow("Staubsaugen", "Boden", null, true, null));
	}

	// The parser reports the missing column once. The same error on every row would only bury it.
	@Test
	void aMissingRequiredColumnIsNotReportedOnEveryRow() {
		remove(PERFORMANCE_TYPES, "cleaning_category");

		assertThat(issues()).isEmpty();
	}

	private void set(CatalogSheet sheet, String column, RawCell cell) {
		rows.get(sheet).put(column, cell);
	}

	private void remove(CatalogSheet sheet, String column) {
		rows.get(sheet).remove(column);
	}

	private List<Issue> issues() {
		return validate().issues();
	}

	private ValidationResult validate() {
		Map<CatalogSheet, List<RawRow>> rowsBySheet = new EnumMap<>(CatalogSheet.class);
		rows.forEach((sheet, cells) -> rowsBySheet.put(sheet, List.of(new RawRow(2, cells, letters(cells)))));
		return validator.validate(new RawWorkbook(rowsBySheet, List.of()));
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
