package com.soobr.lvimport.importing.web;

import com.soobr.lvimport.importing.job.ImportJob;
import com.soobr.lvimport.importing.job.ImportStatus;
import java.time.Instant;
import java.util.UUID;

record ImportJobView(UUID id, String fileName, ImportStatus status, Instant createdAt, Instant importedAt) {

	static ImportJobView from(ImportJob job) {
		return new ImportJobView(job.id(), job.fileName(), job.status(), job.createdAt(), job.importedAt());
	}

}
