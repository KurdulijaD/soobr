package com.soobr.lvimport.importing.web;

import static com.soobr.lvimport.importing.TestWorkbook.row;
import static com.soobr.lvimport.importing.TestWorkbook.workbook;
import static org.assertj.core.api.Assertions.assertThat;

import com.soobr.lvimport.TestcontainersConfiguration;
import com.soobr.lvimport.catalog.CleaningAreaTypeRepository;
import com.soobr.lvimport.catalog.CleaningCategoryRepository;
import com.soobr.lvimport.catalog.CleaningPerformanceTypeRepository;
import com.soobr.lvimport.importing.job.ImportJob;
import com.soobr.lvimport.importing.job.ImportJobRepository;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

// No @Transactional: each commit must run in its own transaction, as in production.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ImportControllerTest {

	private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private ImportJobRepository jobs;

	@Autowired
	private StringRedisTemplate redis;

	@Autowired
	private CleaningAreaTypeRepository areaTypes;

	@Autowired
	private CleaningCategoryRepository categories;

	@Autowired
	private CleaningPerformanceTypeRepository performanceTypes;

	@BeforeEach
	void startWithAnEmptyCatalog() {
		performanceTypes.deleteAllInBatch();
		categories.deleteAllInBatch();
		areaTypes.deleteAllInBatch();
	}

	@Test
	void uploadStoresTheFileByteForByteAsAValidJob() throws Exception {
		byte[] xlsx = smallCatalog();

		UUID id = upload(xlsx);

		assertThat(mvc.get().uri("/api/imports/{id}", id)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{
				  "id": "%s", "fileName": "lv.xlsx", "status": "VALID", "importedAt": null,
				  "summary": { "areaTypes": 2, "categories": 2, "performanceTypes": 2, "errors": 0, "warnings": 0 },
				  "issues": []
				}
				""".formatted(id));
		ImportJob job = jobs.findById(id).orElseThrow();
		assertThat(job.content()).isEqualTo(xlsx);
		assertThat(job.sha256())
			.isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(xlsx)));
	}

	@Test
	void anUploadExpiresAfter24Hours() {
		UUID id = upload(smallCatalog());

		assertThat(redis.getExpire("import-job:" + id))
			.isBetween(Duration.ofHours(24).minusMinutes(1).toSeconds(), Duration.ofHours(24).toSeconds());
	}

	@Test
	void aFileWithErrorsIsStoredAsInvalidWithItsReport() {
		UUID id = upload(workbook()
			.sheet("Area Types", row("Name", "notes"), row("Büro", "2. Stock"))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Boden", "Küche"))
			.sheet("Performance Types", row("Name", "Cleaning Category"), row("Staubsaugen", "Boden"))
			.bytes());

		var json = assertThat(mvc.get().uri("/api/imports/{id}", id)).hasStatusOk().bodyJson();
		json.isLenientlyEqualTo("""
				{
				  "status": "INVALID",
				  "summary": { "areaTypes": 1, "categories": 1, "performanceTypes": 1, "errors": 1, "warnings": 1 },
				  "issues": [
				    { "severity": "ERROR", "code": "UNKNOWN_REFERENCE", "sheet": "Categories", "row": 2, "column": "B",
				      "message": "\\"Küche\\" is not on the sheet \\"Area Types\\"." },
				    { "severity": "WARNING", "code": "COLUMN_IGNORED", "sheet": "Area Types", "row": 1, "column": "B",
				      "message": "Column \\"notes\\" was ignored." }
				  ]
				}
				""");
		// The parser found the warning first, but errors are listed first.
		json.extractingPath("$.issues[*].code").asArray().containsExactly("UNKNOWN_REFERENCE", "COLUMN_IGNORED");
	}

	@Test
	void theReportListsAtMost500IssuesButCountsThemAll() {
		Object[][] categories = new Object[502][];
		categories[0] = row("Name", "Cleaning Area Type");
		for (int i = 1; i < categories.length; i++) {
			categories[i] = row("Kategorie " + i, "Küche");
		}
		UUID id = upload(workbook()
			.sheet("Area Types", row("Name"), row("Büro"))
			.sheet("Categories", categories)
			.sheet("Performance Types", row("Name", "Cleaning Category"))
			.bytes());

		var json = assertThat(mvc.get().uri("/api/imports/{id}", id)).hasStatusOk().bodyJson();
		json.extractingPath("$.summary.errors").isEqualTo(501);
		json.extractingPath("$.issues").asArray().hasSize(500);
	}

	@Test
	void commitImportsTheFileAndTheTreeShowsIt() {
		UUID id = upload(smallCatalog());

		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatusOk().bodyJson().isEqualTo("""
				{ "areaTypes": 2, "categories": 2, "performanceTypes": 2 }
				""");

		assertThat(mvc.get().uri("/api/area-types")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				[
				  { "name": "Büro", "categories": [
				    { "name": "Boden", "code": "BODEN", "sortOrder": 10, "performanceTypes": [
				      { "name": "Staubsaugen", "cleaningSchedule": "WEEKLY", "active": true, "estimatedDurationMinutes": 15 }
				    ] }
				  ] },
				  { "name": "Küche", "categories": [
				    { "name": "Geschirr", "code": null, "sortOrder": null, "performanceTypes": [
				      { "name": "Spülmaschine leeren", "cleaningSchedule": "DAILY", "active": true, "estimatedDurationMinutes": 10 }
				    ] }
				  ] }
				]
				""");
		assertThat(mvc.get().uri("/api/imports/{id}", id)).bodyJson().extractingPath("$.status").isEqualTo("IMPORTED");
	}

	@Test
	void aSecondImportReplacesTheWholeCatalog() {
		commit(upload(smallCatalog()));

		// Büro again: the old rows are deleted before the new ones are inserted, so the unique names don't clash.
		commit(upload(workbook()
			.sheet("Area Types", row("Name"), row("Archiv"), row("Büro"))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Regale", "Archiv"))
			.sheet("Performance Types", row("Name", "Cleaning Category"), row("Abstauben", "Regale"))
			.bytes()));

		assertThat(mvc.get().uri("/api/area-types")).bodyJson()
			.extractingPath("$[*].name").asArray().containsExactly("Archiv", "Büro");
	}

	// Every reference here points to a sheet further down the file.
	@Test
	void aReferenceCanPointToASheetLaterInTheFile() {
		UUID id = upload(workbook()
			.sheet("Performance Types", row("Name", "Cleaning Category"), row("Staubsaugen", "Boden"))
			.sheet("Categories", row("Name", "Cleaning Area Type"), row("Boden", "Büro"))
			.sheet("Area Types", row("Name"), row("Büro"))
			.bytes());

		commit(id);

		assertThat(mvc.get().uri("/api/area-types")).bodyJson()
			.extractingPath("$[0].categories[0].performanceTypes[0].name").isEqualTo("Staubsaugen");
	}

	@Test
	void aFileWithErrorsIsNotImported() {
		commit(upload(smallCatalog()));
		UUID id = upload(workbook().sheet("Area Types", row("Name"), row("Archiv")).bytes());

		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson().extractingPath("$.detail").isEqualTo(
					"The file can't be imported: Sheet \"Categories\" not found. Sheets in this file: Area Types.");
		assertThat(mvc.get().uri("/api/area-types")).bodyJson()
			.extractingPath("$[*].name").asArray().containsExactly("Büro", "Küche");
	}

	@Test
	void aFileWithAWrongValueIsNotImported() {
		commit(upload(smallCatalog()));
		UUID id = upload(workbook()
			.sheet("Area Types", row("Name"), row("Archiv"))
			.sheet("Categories", row("Name", "Sort Order", "Cleaning Area Type"), row("Regale", "zehn", "Archiv"))
			.sheet("Performance Types", row("Name", "Cleaning Category"), row("Abstauben", "Regale"))
			.bytes());

		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson().extractingPath("$.detail").isEqualTo(
					"The file can't be imported: \"Sort Order\" must be a number, got \"zehn\".");
		assertThat(mvc.get().uri("/api/area-types")).bodyJson()
			.extractingPath("$[*].name").asArray().containsExactly("Büro", "Küche");
	}

	@Test
	void aJobCanBeImportedOnlyOnce() {
		UUID id = upload(smallCatalog());
		commit(id);

		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson().extractingPath("$.detail").isEqualTo("This file is already imported.");
	}

	// As if a first click were still importing when the second one arrives.
	@Test
	void aJobThatIsBeingImportedIsNotImportedTwice() {
		UUID id = upload(smallCatalog());
		redis.opsForValue().set("import-job:" + id + ":commit", "");

		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson().extractingPath("$.detail").isEqualTo("This file is being imported right now.");
		assertThat(mvc.get().uri("/api/area-types")).bodyJson().isEqualTo("[]");
	}

	@Test
	void aMalformedIdIsABadRequest() {
		assertThat(mvc.get().uri("/api/imports/not-a-uuid")).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson().extractingPath("$.detail").isEqualTo("\"not-a-uuid\" is not a valid id.");
	}

	@Test
	void committingAnUnknownJobGivesNotFound() {
		assertThat(mvc.post().uri("/api/imports/{id}/commit", UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
	}

	private UUID upload(byte[] xlsx) {
		MvcTestResult result = mvc.post().uri("/api/imports").multipart()
			.file(new MockMultipartFile("file", "lv.xlsx", XLSX, xlsx))
			.exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
		return UUID.fromString(location.substring("/api/imports/".length()));
	}

	private void commit(UUID id) {
		assertThat(mvc.post().uri("/api/imports/{id}/commit", id)).hasStatusOk();
	}

	// Küche is referenced as "küche": references match ignoring case.
	private static byte[] smallCatalog() {
		return workbook()
			.sheet("Area Types", row("Name"), row("Büro"), row("Küche"))
			.sheet("Categories", row("Name", "Code", "Sort Order", "Cleaning Area Type"),
					row("Boden", "BODEN", 10, "Büro"),
					row("Geschirr", null, null, "küche"))
			.sheet("Performance Types",
					row("Name", "Cleaning Category", "Cleaning Schedule", "Active", "Estimated Duration Minutes"),
					row("Staubsaugen", "Boden", "WEEKLY", true, 15),
					row("Spülmaschine leeren", "Geschirr", "DAILY", true, 10))
			.bytes();
	}

}
