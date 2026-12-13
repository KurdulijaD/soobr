package com.soobr.lvimport.importing.report;

import static com.soobr.lvimport.importing.report.Severity.ERROR;
import static com.soobr.lvimport.importing.report.Severity.WARNING;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum IssueCode {

	FILE_EMPTY(ERROR),
	UNSUPPORTED_FORMAT(ERROR),
	FILE_UNREADABLE(ERROR),
	FILE_TOO_LARGE(ERROR),
	TOO_MANY_ROWS(ERROR),
	NO_DATA(ERROR),
	SHEET_MISSING(ERROR),
	SHEET_IGNORED(WARNING),
	COLUMN_MISSING(ERROR),
	COLUMN_DUPLICATE(ERROR),
	COLUMN_IGNORED(WARNING),
	MERGED_CELLS(ERROR),
	ROW_HIDDEN(WARNING),
	REQUIRED(ERROR),
	INVALID_CHARACTERS(ERROR),
	TOO_LONG(ERROR),
	INVALID_CODE(ERROR),
	NOT_A_NUMBER(ERROR),
	OUT_OF_RANGE(ERROR),
	INVALID_ENUM(ERROR),
	INVALID_BOOLEAN(ERROR),
	DUPLICATE(ERROR),
	UNKNOWN_REFERENCE(ERROR),
	MISSING_RECOMMENDED(WARNING);

	private final Severity severity;

}
