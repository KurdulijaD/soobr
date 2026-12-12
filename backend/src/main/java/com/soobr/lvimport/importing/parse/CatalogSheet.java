package com.soobr.lvimport.importing.parse;

import com.soobr.lvimport.catalog.TextNormalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CatalogSheet {

	AREA_TYPES("Area Types", List.of(required("name"))),
	CATEGORIES("Categories",
			List.of(required("name"), optional("code"), optional("sort_order"), required("cleaning_area_type"))),
	PERFORMANCE_TYPES("Performance Types",
			List.of(required("name"), required("cleaning_category"), optional("cleaning_schedule"),
					optional("active"), optional("estimated_duration_minutes")));

	private final String sheetName;

	private final List<Column> columns;

	public static Optional<CatalogSheet> named(String name) {
		String key = key(name);
		return Arrays.stream(values()).filter(sheet -> key(sheet.sheetName).equals(key)).findFirst();
	}

	public Optional<Column> column(String header) {
		String key = key(header);
		return columns.stream().filter(column -> column.name().equals(key)).findFirst();
	}

	private static String key(String name) {
		return TextNormalizer.key(TextNormalizer.clean(name));
	}

	private static Column required(String name) {
		return new Column(name, true);
	}

	private static Column optional(String name) {
		return new Column(name, false);
	}

	public record Column(String name, boolean required) {
	}

}
