package com.soobr.lvimport.importing;

import static com.soobr.lvimport.importing.parse.CatalogSheet.AREA_TYPES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.CATEGORIES;
import static com.soobr.lvimport.importing.parse.CatalogSheet.PERFORMANCE_TYPES;
import static java.util.Comparator.comparing;

import com.soobr.lvimport.catalog.CatalogService;
import com.soobr.lvimport.importing.job.ImportJob;
import com.soobr.lvimport.importing.job.ImportJobRepository;
import com.soobr.lvimport.importing.job.ImportStatus;
import com.soobr.lvimport.importing.parse.RawWorkbook;
import com.soobr.lvimport.importing.parse.XlsxImportParser;
import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.Summary;
import com.soobr.lvimport.importing.validate.CatalogValidator;
import com.soobr.lvimport.importing.validate.ValidationResult;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ImportService {

	private static final int MAX_ISSUES = 500;

	private final ImportJobRepository jobs;
	private final XlsxImportParser parser;
	private final CatalogValidator validator;
	private final CatalogService catalogService;

	public ImportJob upload(String fileName, byte[] content) {
		RawWorkbook workbook = parser.parse(content);
		ValidationResult result = validator.validate(workbook);
		int errors = result.errors().size();
		Summary summary = new Summary(workbook.rows(AREA_TYPES).size(), workbook.rows(CATEGORIES).size(),
				workbook.rows(PERFORMANCE_TYPES).size(), errors, result.issues().size() - errors);
		List<Issue> issues = result.issues().stream().sorted(comparing(Issue::severity)).limit(MAX_ISSUES).toList();

		return jobs.save(ImportJob.uploaded(fileName, content, sha256(content), summary, issues));
	}

	public ImportJob job(UUID id) {
		return jobs.findById(id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"Import job " + id + " does not exist or has expired."));
	}

	public CommitResult commit(UUID id) {
		if (!jobs.claim(id)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This file is being imported right now.");
		}
		try {
			return importJob(id);
		}
		finally {
			jobs.release(id);
		}
	}

	// Postgres and Redis can't commit together, so the job is marked IMPORTED only after the catalog transaction has committed.
	// If the import fails, the job stays VALID and can be tried again.
	private CommitResult importJob(UUID id) {
		ImportJob job = job(id);
		if (job.status() == ImportStatus.IMPORTED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This file is already imported.");
		}

		ValidationResult result = validator.validate(parser.parse(job.content()));
		List<Issue> errors = result.errors();
		if (!errors.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"The file can't be imported: " + errors.getFirst().message());
		}

		catalogService.replaceCatalog(result.areaTypes(), result.categories(), result.performanceTypes());
		jobs.save(job.imported());
		return new CommitResult(result.areaTypes().size(), result.categories().size(),
				result.performanceTypes().size());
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
