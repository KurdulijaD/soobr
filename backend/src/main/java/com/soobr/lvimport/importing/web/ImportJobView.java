package com.soobr.lvimport.importing.web;

import com.soobr.lvimport.importing.job.ImportJob;
import com.soobr.lvimport.importing.job.ImportStatus;
import com.soobr.lvimport.importing.report.Issue;
import com.soobr.lvimport.importing.report.IssueCode;
import com.soobr.lvimport.importing.report.Severity;
import com.soobr.lvimport.importing.report.Summary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record ImportJobView(UUID id, String fileName, ImportStatus status, Instant createdAt, Instant importedAt,
		Summary summary, List<IssueView> issues) {

	static ImportJobView from(ImportJob job) {
		return new ImportJobView(job.id(), job.fileName(), job.status(), job.createdAt(), job.importedAt(),
				job.summary(), job.issues().stream().map(IssueView::from).toList());
	}

	record IssueView(Severity severity, IssueCode code, String sheet, Integer row, String column, String message) {

		static IssueView from(Issue issue) {
			return new IssueView(issue.severity(), issue.code(), issue.sheet(), issue.row(), issue.column(),
					issue.message());
		}

	}

}
