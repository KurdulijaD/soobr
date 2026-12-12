package com.soobr.lvimport.importing.web;

import com.soobr.lvimport.importing.CommitResult;
import com.soobr.lvimport.importing.ImportService;
import com.soobr.lvimport.importing.job.ImportJob;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
@RequiredArgsConstructor
class ImportController {

	private final ImportService imports;

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<ImportJobView> upload(@RequestParam MultipartFile file) throws IOException {
		ImportJob job = imports.upload(file.getOriginalFilename(), file.getBytes());
		return ResponseEntity.created(URI.create("/api/imports/" + job.id())).body(ImportJobView.from(job));
	}

	@GetMapping("/{id}")
	ImportJobView job(@PathVariable UUID id) {
		return ImportJobView.from(imports.job(id));
	}

	@PostMapping("/{id}/commit")
	CommitResult commit(@PathVariable UUID id) {
		return imports.commit(id);
	}

}
