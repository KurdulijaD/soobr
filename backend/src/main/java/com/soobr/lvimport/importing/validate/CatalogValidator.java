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
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class CatalogValidator {

	public ValidationResult validate(RawWorkbook workbook) {
		List<Issue> issues = new ArrayList<>(workbook.issues());
		List<AreaTypeRow> areaTypes = rows(workbook, AREA_TYPES, issues, cells -> new AreaTypeRow(cells.text("name")));
		List<CategoryRow> categories = rows(workbook, CATEGORIES, issues,
				cells -> new CategoryRow(cells.text("name"), cells.code("code"), cells.integer("sort_order"),
						cells.text("cleaning_area_type")));
		List<PerformanceTypeRow> performanceTypes = rows(workbook, PERFORMANCE_TYPES, issues,
				cells -> new PerformanceTypeRow(cells.text("name"), cells.text("cleaning_category"),
						cells.schedule("cleaning_schedule"), cells.active("active"),
						cells.minutes("estimated_duration_minutes")));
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
