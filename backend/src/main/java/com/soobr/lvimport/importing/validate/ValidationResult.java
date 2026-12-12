package com.soobr.lvimport.importing.validate;

import com.soobr.lvimport.catalog.CatalogService.AreaTypeRow;
import com.soobr.lvimport.catalog.CatalogService.CategoryRow;
import com.soobr.lvimport.catalog.CatalogService.PerformanceTypeRow;
import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.Severity;
import java.util.List;

public record ValidationResult(List<Issue> issues, List<AreaTypeRow> areaTypes, List<CategoryRow> categories,
		List<PerformanceTypeRow> performanceTypes) {

	public List<Issue> errors() {
		return issues.stream().filter(issue -> issue.severity() == Severity.ERROR).toList();
	}

}
