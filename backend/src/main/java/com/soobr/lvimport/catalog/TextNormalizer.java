package com.soobr.lvimport.catalog;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class TextNormalizer {

	private static final Pattern NON_BREAKING_SPACES = Pattern.compile("[\\u00A0\\u2007\\u202F]");
	private static final Pattern ZERO_WIDTH_CHARACTERS = Pattern.compile("[\\u200B\\u200C\\u200D\\uFEFF]");
	private static final Pattern WHITESPACE_RUNS = Pattern.compile("\\s+");

	private TextNormalizer() {
	}

	/**
	 * The value to validate, show and store: same letters and same case as in the file, without the invisible
	 * differences.
	 */
	public static String clean(String raw) {
		String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
		text = NON_BREAKING_SPACES.matcher(text).replaceAll(" ");
		text = ZERO_WIDTH_CHARACTERS.matcher(text).replaceAll("");
		return WHITESPACE_RUNS.matcher(text.strip()).replaceAll(" ");
	}

	/**
	 * What names are compared by, in memory only: the cleaned value in lower case.
	 */
	public static String key(String cleaned) {
		return cleaned.toLowerCase(Locale.ROOT);
	}

}
