package com.soobr.lvimport.importing.report;

public record Issue(IssueCode code, String sheet, Integer row, String column, String message) {

	public Severity severity() {
		return code.getSeverity();
	}

}
