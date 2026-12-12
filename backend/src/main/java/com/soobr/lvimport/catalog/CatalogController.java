package com.soobr.lvimport.catalog;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class CatalogController {

	private final CatalogService catalog;

	@GetMapping("/api/area-types")
	List<AreaTypeView> areaTypes() {
		return catalog.readTree();
	}

}
