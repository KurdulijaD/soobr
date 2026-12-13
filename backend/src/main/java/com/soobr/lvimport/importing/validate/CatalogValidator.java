package com.soobr.lvimport.importing.validate;

import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.CATEGORIES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;

import com.soobr.lvimport.catalog.CatalogService.AreaTypeRow;
import com.soobr.lvimport.catalog.CatalogService.CategoryRow;
import com.soobr.lvimport.catalog.CatalogService.PerformanceTypeRow;
import com.soobr.lvimport.importing.parse.CatalogSheet;
import com.soobr.lvimport.importing.parse.RawRow;
import com.soobr.lvimport.importing.parse.RawWorkbook;
import com.soobr.lvimport.importing.report.Issue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class CatalogValidator {

	public ValidationResult validate(RawWorkbook workbook) {
		// With a missing sheet or column, the row checks would only give follow-up errors.
		if (!workbook.errors().isEmpty()) {
			return new ValidationResult(workbook.issues(), List.of(), List.of(), List.of());
		}
		List<Issue> issues = new ArrayList<>(workbook.issues());
		Map<String, Integer> areaTypeNames = new HashMap<>();
		Map<String, Integer> categoryNames = new HashMap<>();
		Map<String, Integer> codes = new HashMap<>();
		Map<String, Integer> performanceTypeNames = new HashMap<>();

		List<AreaTypeRow> areaTypes = rows(workbook, AREA_TYPES, issues,
				cells -> new AreaTypeRow(cells.unique("Name", cells.text("Name"), areaTypeNames)));
		List<CategoryRow> categories = rows(workbook, CATEGORIES, issues,
				cells -> new CategoryRow(cells.unique("Name", cells.text("Name"), categoryNames),
						cells.unique("Code", cells.code("Code"), codes), cells.integer("Sort Order"),
						cells.reference("Cleaning Area Type", AREA_TYPES, areaTypeNames)));
		List<PerformanceTypeRow> performanceTypes = rows(workbook, PERFORMANCE_TYPES, issues,
				cells -> new PerformanceTypeRow(cells.unique("Name", cells.text("Name"), performanceTypeNames),
						cells.reference("Cleaning Category", CATEGORIES, categoryNames),
						cells.schedule("Cleaning Schedule"), cells.active("Active"),
						cells.minutes("Estimated Duration Minutes")));
		return new ValidationResult(issues, areaTypes, categories, performanceTypes);
	}

	// A row with an error is left out. Warnings don't stop a row.
	private static <T> List<T> rows(RawWorkbook workbook, CatalogSheet sheet, List<Issue> issues,
			Function<Cells, T> read) {
		List<T> rows = new ArrayList<>();
		for (RawRow raw : workbook.rows(sheet)) {
			Cells cells = new Cells(sheet, raw);
			T row = read.apply(cells);
			issues.addAll(cells.issues());
			if (!cells.hasErrors()) {
				rows.add(row);
			}
		}
		return rows;
	}

}
