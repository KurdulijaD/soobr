package com.soobr.lvimport.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

	@Test
	void decomposedUmlautMatchesComposedUmlaut() {
		String typedOnAMac = "Bu\u0308ro"; // a plain u followed by a combining diaeresis

		assertThat(typedOnAMac).isNotEqualTo("Büro");
		assertThat(TextNormalizer.clean(typedOnAMac)).isEqualTo("Büro");
	}

	@Test
	void nbspAfterNameIsNotADifferentName() {
		assertThat(TextNormalizer.clean("Büro\u00A0")).isEqualTo("Büro");
	}

	@Test
	void zeroWidthCharactersAreRemoved() {
		assertThat(TextNormalizer.clean("\uFEFFBü\u200Bro")).isEqualTo("Büro");
	}

	@Test
	void spacesAreStrippedAndCollapsed() {
		assertThat(TextNormalizer.clean("  Feucht \t  wischen  ")).isEqualTo("Feucht wischen");
	}

	@Test
	void cleanKeepsTheCaseButTheKeyIgnoresIt() {
		assertThat(TextNormalizer.clean("BÜRO")).isEqualTo("BÜRO");
		assertThat(TextNormalizer.key("BÜRO")).isEqualTo(TextNormalizer.key("Büro")).isEqualTo("büro");
	}

}
