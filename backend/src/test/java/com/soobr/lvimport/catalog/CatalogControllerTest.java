package com.soobr.lvimport.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.soobr.lvimport.TestcontainersConfiguration;
import com.soobr.lvimport.catalog.CatalogService.AreaTypeRow;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CatalogControllerTest {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private CleaningAreaTypeRepository areaTypes;

	@Autowired
	private CleaningCategoryRepository categories;

	@Autowired
	private CleaningPerformanceTypeRepository performanceTypes;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private CatalogService catalogService;

	@BeforeEach
	void startWithAnEmptyCatalog() {
		performanceTypes.deleteAllInBatch();
		categories.deleteAllInBatch();
		areaTypes.deleteAllInBatch();
	}

	@Test
	void returnsAnEmptyListBeforeTheFirstImport() {
		assertThat(mvc.get().uri("/api/area-types")).hasStatusOk().bodyJson().isEqualTo("[]");
	}

	@Test
	void returnsEveryAreaTypeWithItsCategoriesAndPerformanceTypes() {
		saveSmallCatalog();

		// Lenient: ignores the generated ids and the order, which the next test checks.
		assertThat(mvc.get().uri("/api/area-types")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				[
				  { "name": "Archiv", "categories": [] },
				  { "name": "Büro", "categories": [
				    { "name": "Fenster", "code": null, "sortOrder": 10, "performanceTypes": [] },
				    { "name": "Boden", "code": "BODEN", "sortOrder": 20, "performanceTypes": [
				      { "name": "Feucht wischen", "cleaningSchedule": null, "active": false,
				        "estimatedDurationMinutes": null },
				      { "name": "Staubsaugen", "cleaningSchedule": "WEEKLY", "active": true,
				        "estimatedDurationMinutes": 15 }
				    ] },
				    { "name": "Entsorgung", "code": "ENTSORGUNG", "sortOrder": 20, "performanceTypes": [] },
				    { "name": "Abfall", "code": null, "sortOrder": null, "performanceTypes": [] }
				  ] },
				  { "name": "Küche", "categories": [
				    { "name": "Geschirr", "code": null, "sortOrder": 1, "performanceTypes": [
				      { "name": "Spülmaschine leeren", "cleaningSchedule": "DAILY", "active": true,
				        "estimatedDurationMinutes": 10 }
				    ] }
				  ] }
				]
				""");
	}

	@Test
	void sortsCategoriesBySortOrderThenNameWithBlanksLastAndEverythingElseByName() {
		saveSmallCatalog();

		var json = assertThat(mvc.get().uri("/api/area-types")).hasStatusOk().bodyJson();
		json.extractingPath("$[*].name").asArray().containsExactly("Archiv", "Büro", "Küche");
		json.extractingPath("$[1].categories[*].name").asArray()
			.containsExactly("Fenster", "Boden", "Entsorgung", "Abfall");
		json.extractingPath("$[1].categories[1].performanceTypes[*].name").asArray()
			.containsExactly("Feucht wischen", "Staubsaugen");
	}

	@Test
	void readsTheWholeTreeWithThreeQueries() {
		saveSmallCatalog();
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();

		assertThat(mvc.get().uri("/api/area-types")).hasStatusOk();

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
	}

	// An import's validation stops this first. Here the database refuses it after the old catalog is deleted.
	@Test
	void aFailedReplaceKeepsTheOldCatalog() {
		saveSmallCatalog();

		assertThatThrownBy(() -> catalogService.replaceCatalog(
				List.of(new AreaTypeRow("Lager"), new AreaTypeRow("LAGER")), List.of(), List.of()))
			.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(mvc.get().uri("/api/area-types")).bodyJson()
			.extractingPath("$[*].name").asArray().containsExactly("Archiv", "Büro", "Küche");
	}

	// Saved out of display order, so the tests prove the sorting.
	private void saveSmallCatalog() {
		CleaningAreaType kueche = areaTypes.save(new CleaningAreaType("Küche"));
		CleaningAreaType buero = areaTypes.save(new CleaningAreaType("Büro"));
		areaTypes.save(new CleaningAreaType("Archiv"));

		CleaningCategory boden = categories.save(new CleaningCategory("Boden", "BODEN", 20, buero));
		CleaningCategory geschirr = categories.save(new CleaningCategory("Geschirr", null, 1, kueche));
		categories.saveAll(List.of(
				new CleaningCategory("Abfall", null, null, buero), // blank sort_order: last
				new CleaningCategory("Entsorgung", "ENTSORGUNG", 20, buero), // ties with Boden: name decides
				new CleaningCategory("Fenster", null, 10, buero)));

		performanceTypes.saveAll(List.of(
				new CleaningPerformanceType("Staubsaugen", boden, CleaningSchedule.WEEKLY, true, 15),
				new CleaningPerformanceType("Feucht wischen", boden, null, false, null),
				new CleaningPerformanceType("Spülmaschine leeren", geschirr, CleaningSchedule.DAILY, true, 10)));
	}

}
