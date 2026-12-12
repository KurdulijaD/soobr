package com.soobr.lvimport.importing.job;

import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.Summary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ImportJob(UUID id, String fileName, String sha256, byte[] content, ImportStatus status,
		Instant createdAt, Instant importedAt, Summary summary, List<Issue> issues) {

	public static ImportJob uploaded(String fileName, byte[] content, String sha256, Summary summary,
			List<Issue> issues) {
		ImportStatus status = summary.errors() == 0 ? ImportStatus.VALID : ImportStatus.INVALID;
		return new ImportJob(UUID.randomUUID(), fileName, sha256, content, status, Instant.now(), null, summary,
				issues);
	}

	public ImportJob imported() {
		return new ImportJob(id, fileName, sha256, content, ImportStatus.IMPORTED, createdAt, Instant.now(), summary,
				issues);
	}

}
