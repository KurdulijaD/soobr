package com.soobr.lvimport.catalog;

import java.util.List;

record AreaTypeView(Long id, String name, List<CategoryView> categories) {

	record CategoryView(Long id, String name, String code, Integer sortOrder,
			List<PerformanceTypeView> performanceTypes) {
	}

	record PerformanceTypeView(Long id, String name, CleaningSchedule cleaningSchedule, boolean active,
			Integer estimatedDurationMinutes) {
	}

}
