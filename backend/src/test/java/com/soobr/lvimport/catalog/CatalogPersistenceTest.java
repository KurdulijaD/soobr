package com.soobr.lvimport.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.soobr.lvimport.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
class CatalogPersistenceTest {

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private CleaningAreaTypeRepository areaTypes;

	@Autowired
	private CleaningCategoryRepository categories;

	@Autowired
	private CleaningPerformanceTypeRepository performanceTypes;

	@Test
	void savesAndReadsBackASmallTree() {
		CleaningAreaType buero = areaTypes.save(new CleaningAreaType("Büro"));
		CleaningCategory feedback = categories.save(new CleaningCategory("Feedback", "FEEDBACK", 10, buero));
		performanceTypes.saveAll(List.of(
				new CleaningPerformanceType("Feedback", feedback, CleaningSchedule.WEEKLY, true, 5),
				new CleaningPerformanceType("Test", feedback, null, false, null)));
		entityManager.flush();
		entityManager.clear();

		List<CleaningPerformanceType> saved = performanceTypes.findAll(Sort.by("name"));

		assertThat(saved)
			.extracting(CleaningPerformanceType::getName, CleaningPerformanceType::getCleaningSchedule,
					CleaningPerformanceType::isActive, CleaningPerformanceType::getEstimatedDurationMinutes)
			.containsExactly(tuple("Feedback", CleaningSchedule.WEEKLY, true, 5), tuple("Test", null, false, null));
		CleaningCategory category = saved.getFirst().getCategory();
		assertThat(category.getCode()).isEqualTo("FEEDBACK");
		assertThat(category.getSortOrder()).isEqualTo(10);
		assertThat(category.getAreaType().getName()).isEqualTo("Büro");
	}

	@ParameterizedTest
	@EnumSource(CleaningSchedule.class)
	void storesEveryCleaningSchedule(CleaningSchedule schedule) {
		CleaningAreaType buero = areaTypes.save(new CleaningAreaType("Büro"));
		CleaningCategory boden = categories.save(new CleaningCategory("Boden", null, null, buero));

		CleaningPerformanceType saved = entityManager
			.persistFlushFind(new CleaningPerformanceType("Staubsaugen", boden, schedule, true, 15));

		assertThat(saved.getCleaningSchedule()).isEqualTo(schedule);
	}

	@Test
	void storesANameExactlyAsItIsSent() {
		String windows = "Büro";
		String mac = "Bu\u0308ro";

		assertThat(entityManager.persistFlushFind(new CleaningAreaType(windows)).getName()).isEqualTo(windows);
		assertThat(entityManager.persistFlushFind(new CleaningAreaType(mac)).getName()).isEqualTo(mac);
	}

	@Test
	void refusesTheSameNameTwiceIgnoringCase() {
		entityManager.persistAndFlush(new CleaningAreaType("Büro"));

		assertThatThrownBy(() -> entityManager.persistAndFlush(new CleaningAreaType("BÜRO")))
			.rootCause()
			.hasMessageContaining("ux_area_type_name");
	}

}
