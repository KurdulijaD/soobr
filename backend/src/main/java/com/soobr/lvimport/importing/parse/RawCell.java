package com.soobr.lvimport.importing.parse;

public sealed interface RawCell {

	record Blank() implements RawCell {
	}

	// Cleaned and never empty: a cell with only spaces is Blank.
	record Text(String value) implements RawCell {
	}

	// Text columns use what Excel shows (3, not 3.0).
	record Num(double value, String shown) implements RawCell {
	}

	record Bool(boolean value) implements RawCell {
	}

	// What Excel shows instead of a value.
	record FormulaError(String shown) implements RawCell {
	}

}
