package com.soobr.lvimport.importing.parse;

import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.Severity;
import java.util.List;
import java.util.Map;

public record RawWorkbook(Map<CatalogSheet, List<RawRow>> rowsBySheet, List<Issue> issues) {

	static RawWorkbook unreadable(Issue issue) {
		return new RawWorkbook(Map.of(), List.of(issue));
	}

	// A missing sheet has no rows.
	public List<RawRow> rows(CatalogSheet sheet) {
		return rowsBySheet.getOrDefault(sheet, List.of());
	}

	public List<Issue> errors() {
		return issues.stream().filter(issue -> issue.severity() == Severity.ERROR).toList();
	}

}
