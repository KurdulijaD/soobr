package com.soobr.lvimport.importing.validate;

import static com.soobr.lvimport.importing.report.IssueCode.DUPLICATE;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_BOOLEAN;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CHARACTERS;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_CODE;
import static com.soobr.lvimport.importing.report.IssueCode.INVALID_ENUM;
import static com.soobr.lvimport.importing.report.IssueCode.MISSING_RECOMMENDED;
import static com.soobr.lvimport.importing.report.IssueCode.NOT_A_NUMBER;
import static com.soobr.lvimport.importing.report.IssueCode.OUT_OF_RANGE;
import static com.soobr.lvimport.importing.report.IssueCode.REQUIRED;
import static com.soobr.lvimport.importing.report.IssueCode.TOO_LONG;
import static com.soobr.lvimport.importing.report.IssueCode.UNKNOWN_REFERENCE;

import com.soobr.lvimport.catalog.CleaningSchedule;
import com.soobr.lvimport.catalog.TextNormalizer;
import com.soobr.lvimport.importing.parse.CatalogSheet;
import com.soobr.lvimport.importing.parse.RawCell;
import com.soobr.lvimport.importing.parse.RawRow;
import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.IssueCode;
import com.soobr.lvimport.importing.report.Severity;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class Cells {

	private static final int MAX_TEXT_LENGTH = 255;
	private static final Pattern CODE = Pattern.compile("[A-Z0-9_]{1,20}");
	private static final Pattern HIDDEN_CHARACTERS = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}&&[^\\t]]");

	// Booleans specific for German language
	private static final Map<String, Boolean> BOOLEANS = Map.of("true", true, "false", false, "yes", true, "no",
			false, "1", true, "0", false, "ja", true, "nein", false, "wahr", true, "falsch", false);

	private static final String SCHEDULES = Arrays.stream(CleaningSchedule.values())
		.map(Enum::name)
		.collect(Collectors.joining(", "));

	private final CatalogSheet sheet;
	private final RawRow row;
	private final List<Issue> issues = new ArrayList<>();

	Cells(CatalogSheet sheet, RawRow row) {
		this.sheet = sheet;
		this.row = row;
	}

	List<Issue> issues() {
		return issues;
	}

	boolean hasErrors() {
		return issues.stream().anyMatch(issue -> issue.severity() == Severity.ERROR);
	}

	String text(String column) {
		RawCell cell = cell(column);
		if (cell == null) {
			return null;
		}
		if (cell instanceof RawCell.Blank) {
			add(REQUIRED, column, quoted(column) + " is required.");
			return null;
		}
		if (HIDDEN_CHARACTERS.matcher(cell.shown()).find()) {
			add(INVALID_CHARACTERS, column,
					quoted(column) + " contains a line break or another hidden character. Type it on one line.");
			return null;
		}
		String text = clean(cell);
		// Counted as Postgres counts varchar(255): in characters, so an emoji counts once.
		int length = text.codePointCount(0, text.length());
		if (length > MAX_TEXT_LENGTH) {
			add(TOO_LONG, column,
					quoted(column) + " has " + length + " characters. The limit is " + MAX_TEXT_LENGTH + ".");
			return null;
		}
		return text;
	}

	String code(String column) {
		RawCell cell = cell(column);
		if (cell == null || cell instanceof RawCell.Blank) {
			return null;
		}
		String text = clean(cell);
		String code = text.toUpperCase(Locale.ROOT);
		if (!CODE.matcher(code).matches()) {
			add(INVALID_CODE, column, "\"" + text + "\" is not a valid code."
					+ " Use up to 20 letters A to Z, digits or underscores, for example BODEN.");
			return null;
		}
		return code;
	}

	Integer integer(String column) {
		RawCell cell = cell(column);
		return cell == null || cell instanceof RawCell.Blank ? null : number(column, cell);
	}

	Integer minutes(String column) {
		RawCell cell = cell(column);
		if (cell == null) {
			return null;
		}
		if (cell instanceof RawCell.Blank) {
			missingRecommended(column);
			return null;
		}
		Integer minutes = number(column, cell);
		if (minutes != null && minutes <= 0) {
			add(OUT_OF_RANGE, column, quoted(column) + " must be greater than 0, got " + clean(cell) + ".");
			return null;
		}
		return minutes;
	}

	CleaningSchedule schedule(String column) {
		RawCell cell = cell(column);
		if (cell == null) {
			return null;
		}
		if (cell instanceof RawCell.Blank) {
			missingRecommended(column);
			return null;
		}
		String text = clean(cell);
		for (CleaningSchedule schedule : CleaningSchedule.values()) {
			if (schedule.name().equalsIgnoreCase(text)) {
				return schedule;
			}
		}
		add(INVALID_ENUM, column, "\"" + text + "\" is not a cleaning schedule. Allowed: " + SCHEDULES + ".");
		return null;
	}

	// Blank means TRUE: a performance type in the file is in use unless it says otherwise.
	boolean active(String column) {
		RawCell cell = cell(column);
		if (cell == null || cell instanceof RawCell.Blank) {
			return true;
		}
		String text = clean(cell);
		Boolean value = BOOLEANS.get(TextNormalizer.key(text));
		if (value == null) {
			add(INVALID_BOOLEAN, column, quoted(column) + " must be TRUE or FALSE, got \"" + text + "\".");
			return true;
		}
		return value;
	}

	String unique(String column, String value, Map<String, Integer> seen) {
		if (value == null) {
			return null;
		}
		Integer first = seen.putIfAbsent(TextNormalizer.key(value), row.excelRow());
		if (first != null) {
			add(DUPLICATE, column, "\"" + value + "\" is already in row " + first + ".");
		}
		return value;
	}

	String reference(String column, CatalogSheet target, Map<String, Integer> names) {
		String value = text(column);
		if (value != null && !names.containsKey(TextNormalizer.key(value))) {
			add(UNKNOWN_REFERENCE, column, "\"" + value + "\" is not on the sheet \"" + target.getSheetName() + "\".");
		}
		return value;
	}

	// Rounded: the database stores whole numbers.
	private Integer number(String column, RawCell cell) {
		try {
			double number = cell instanceof RawCell.Num(double value, _) ? value
					: new BigDecimal(clean(cell)).doubleValue();
			return Math.toIntExact(Math.round(number));
		}
		catch (NumberFormatException e) {
			add(NOT_A_NUMBER, column, quoted(column) + " must be a number, got \"" + clean(cell) + "\".");
		}
		catch (ArithmeticException e) {
			add(OUT_OF_RANGE, column, quoted(column) + " is out of range, got " + clean(cell) + ".");
		}
		return null;
	}

	// Null when the sheet has no such column. A missing required column is already an error from the parser.
	private RawCell cell(String column) {
		return row.columnLetters().containsKey(column) ? row.cell(column) : null;
	}

	private void missingRecommended(String column) {
		add(MISSING_RECOMMENDED, column, quoted(column) + " is empty. Without it, this task can't be planned.");
	}

	private void add(IssueCode code, String column, String message) {
		issues.add(new Issue(code, sheet.getSheetName(), row.excelRow(), row.columnLetters().get(column), message));
	}

	private static String clean(RawCell cell) {
		return TextNormalizer.clean(cell.shown());
	}

	private static String quoted(String column) {
		return "\"" + column + "\"";
	}

}
