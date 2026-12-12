package com.soobr.lvimport.importing.parse;

public sealed interface RawCell {

	String shown();

	record Blank() implements RawCell {

		@Override
		public String shown() {
			return "";
		}

	}

	// As typed, so the validator can still find line breaks.
	record Text(String shown) implements RawCell {
	}

	// Text columns use what Excel shows (3, not 3.0).
	record Num(double value, String shown) implements RawCell {
	}

	record Bool(boolean value) implements RawCell {

		@Override
		public String shown() {
			return value ? "TRUE" : "FALSE";
		}

	}

}
