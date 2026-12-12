package com.soobr.lvimport.importing;

import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.CATEGORIES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;

import com.soobr.lvimport.catalog.CatalogService;
import com.soobr.lvimport.catalog.CatalogService.AreaTypeRow;
import com.soobr.lvimport.catalog.CatalogService.CategoryRow;
import com.soobr.lvimport.catalog.CatalogService.PerformanceTypeRow;
import com.soobr.lvimport.catalog.CleaningSchedule;
import com.soobr.lvimport.importing.job.ImportJob;
import com.soobr.lvimport.importing.job.ImportJobRepository;
import com.soobr.lvimport.importing.parse.RawCell;
import com.soobr.lvimport.importing.parse.RawRow;
import com.soobr.lvimport.importing.parse.RawWorkbook;
import com.soobr.lvimport.importing.parse.XlsxImportParser;
import com.soobr.lvimport.importing.report.Issue;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ImportService {

	private final ImportJobRepository jobs;
	private final XlsxImportParser parser;
	private final CatalogService catalogService;

	public ImportJob upload(String fileName, byte[] content) {
		return jobs.save(ImportJob.uploaded(fileName, content, sha256(content)));
	}

	public ImportJob job(UUID id) {
		return jobs.findById(id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"Import job " + id + " does not exist or has expired."));
	}

	// Postgres and Redis can't commit together, so the job is marked IMPORTED only after the catalog transaction has committed.
	// If the import fails, the job stays VALID and can be tried again.
	public CommitResult commit(UUID id) {
		ImportJob job = job(id);
		RawWorkbook workbook = parser.parse(job.content());
		List<Issue> errors = workbook.errors();
		if (!errors.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"The file can't be imported: " + errors.getFirst().message());
		}

		// Takes the values as they are. Nothing checks them yet, so a bad value fails the commit.
		List<AreaTypeRow> areaTypes = workbook.rows(AREA_TYPES).stream()
			.map(row -> new AreaTypeRow(text(row, "name")))
			.toList();
		List<CategoryRow> categories = workbook.rows(CATEGORIES).stream()
			.map(row -> new CategoryRow(text(row, "name"), code(row, "code"), integer(row, "sort_order"),
					text(row, "cleaning_area_type")))
			.toList();
		List<PerformanceTypeRow> performanceTypes = workbook.rows(PERFORMANCE_TYPES).stream()
			.map(row -> new PerformanceTypeRow(text(row, "name"), text(row, "cleaning_category"),
					schedule(row, "cleaning_schedule"), active(row, "active"),
					integer(row, "estimated_duration_minutes")))
			.toList();
		catalogService.replaceCatalog(areaTypes, categories, performanceTypes);
		jobs.save(job.imported());
		return new CommitResult(areaTypes.size(), categories.size(), performanceTypes.size());
	}

	private static String text(RawRow row, String column) {
		return switch (row.cell(column)) {
			case RawCell.Text(String value) -> value;
			case RawCell.Num(_, String shown) -> shown;
			case RawCell.Bool(boolean value) -> String.valueOf(value);
			case RawCell.FormulaError(String shown) -> shown;
			case RawCell.Blank() -> null;
		};
	}

	private static String code(RawRow row, String column) {
		String value = text(row, column);
		return value == null ? null : value.toUpperCase(Locale.ROOT);
	}

	private static Integer integer(RawRow row, String column) {
		String value = text(row, column);
		return value == null ? null : Integer.valueOf(value);
	}

	private static CleaningSchedule schedule(RawRow row, String column) {
		String value = text(row, column);
		return value == null ? null : CleaningSchedule.valueOf(value.toUpperCase(Locale.ROOT));
	}

	// The spec: a blank "active" means true.
	private static boolean active(RawRow row, String column) {
		String value = text(row, column);
		return value == null || Boolean.parseBoolean(value);
	}

	private static String sha256(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Every Java runtime has SHA-256", e);
		}
	}

}
