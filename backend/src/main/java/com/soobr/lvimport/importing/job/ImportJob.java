package com.soobr.lvimport.importing.job;

import java.time.Instant;
import java.util.UUID;

public record ImportJob(UUID id, String fileName, String sha256, byte[] content, ImportStatus status,
		Instant createdAt, Instant importedAt) {

	public static ImportJob uploaded(String fileName, byte[] content, String sha256) {
		return new ImportJob(UUID.randomUUID(), fileName, sha256, content, ImportStatus.VALID, Instant.now(), null);
	}

	public ImportJob imported() {
		return new ImportJob(id, fileName, sha256, content, ImportStatus.IMPORTED, createdAt, Instant.now());
	}

}
