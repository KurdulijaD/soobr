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

	AREA_TYPES("Area Types", List.of(required("Name"))),
	CATEGORIES("Categories",
			List.of(required("Name"), optional("Code"), optional("Sort Order"), required("Cleaning Area Type"))),
	PERFORMANCE_TYPES("Performance Types",
			List.of(required("Name"), required("Cleaning Category"), optional("Cleaning Schedule"),
					optional("Active"), optional("Estimated Duration Minutes")));

	private final String sheetName;

	private final List<Column> columns;

	public static Optional<CatalogSheet> named(String name) {
		String key = key(name);
		return Arrays.stream(values()).filter(sheet -> key(sheet.sheetName).equals(key)).findFirst();
	}

	public Optional<Column> column(String header) {
		String key = key(header);
		return columns.stream().filter(column -> key(column.name()).equals(key)).findFirst();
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
