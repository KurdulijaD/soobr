package com.soobr.lvimport.importing.parse;

import java.util.Map;

public record RawRow(int excelRow, Map<String, RawCell> cells, Map<String, String> columnLetters) {

	// An optional column the file leaves out reads as blank.
	public RawCell cell(String column) {
		return cells.getOrDefault(column, new RawCell.Blank());
	}

}
