package com.soobr.lvimport.catalog;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toUnmodifiableList;

import com.soobr.lvimport.catalog.AreaTypeView.CategoryView;
import com.soobr.lvimport.catalog.AreaTypeView.PerformanceTypeView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CatalogService {

	private final CleaningAreaTypeRepository areaTypes;
	private final CleaningCategoryRepository categories;
	private final CleaningPerformanceTypeRepository performanceTypes;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public List<AreaTypeView> readTree() {
		List<CleaningAreaType> areaTypeRows = areaTypes.findAllByOrderByNameAsc();
		List<CleaningCategory> categoryRows = categories.findAllInDisplayOrder();
		List<CleaningPerformanceType> performanceTypeRows = performanceTypes.findAllByOrderByNameAsc();

		Map<Long, List<PerformanceTypeView>> performanceTypesByCategory = performanceTypeRows.stream()
			.collect(groupingBy(p -> p.getCategory().getId(),
					mapping(CatalogService::performanceTypeView, toUnmodifiableList())));
		Map<Long, List<CategoryView>> categoriesByAreaType = categoryRows.stream()
			.collect(groupingBy(c -> c.getAreaType().getId(),
					mapping(c -> categoryView(c, performanceTypesByCategory.getOrDefault(c.getId(), List.of())),
							toUnmodifiableList())));
		return areaTypeRows.stream()
			.map(a -> new AreaTypeView(a.getId(), a.getName(), categoriesByAreaType.getOrDefault(a.getId(), List.of())))
			.toList();
	}

	@Transactional
	public void replaceCatalog(List<AreaTypeRow> areaTypeRows, List<CategoryRow> categoryRows,
			List<PerformanceTypeRow> performanceTypeRows) {
		// One replace at a time. Two imports running together could otherwise leave a mix of both files.
		areaTypes.lockTable();
		performanceTypes.deleteAllInBatch();
		categories.deleteAllInBatch();
		areaTypes.deleteAllInBatch();

		Map<String, CleaningAreaType> areaTypeByKey = new HashMap<>();
		for (AreaTypeRow row : areaTypeRows) {
			areaTypeByKey.put(TextNormalizer.key(row.name()), areaTypes.save(new CleaningAreaType(row.name())));
		}
		Map<String, CleaningCategory> categoryByKey = new HashMap<>();
		for (CategoryRow row : categoryRows) {
			CleaningAreaType areaType = areaTypeByKey.get(TextNormalizer.key(row.areaType()));
			categoryByKey.put(TextNormalizer.key(row.name()),
					categories.save(new CleaningCategory(row.name(), row.code(), row.sortOrder(), areaType)));
		}
		for (PerformanceTypeRow row : performanceTypeRows) {
			CleaningCategory category = categoryByKey.get(TextNormalizer.key(row.category()));
			performanceTypes.save(new CleaningPerformanceType(row.name(), category, row.cleaningSchedule(),
					row.active(), row.estimatedDurationMinutes()));
		}
	}

	private static CategoryView categoryView(CleaningCategory category, List<PerformanceTypeView> performanceTypes) {
		return new CategoryView(category.getId(), category.getName(), category.getCode(), category.getSortOrder(),
				performanceTypes);
	}

	private static PerformanceTypeView performanceTypeView(CleaningPerformanceType performanceType) {
		return new PerformanceTypeView(performanceType.getId(), performanceType.getName(),
				performanceType.getCleaningSchedule(), performanceType.isActive(),
				performanceType.getEstimatedDurationMinutes());
	}

	public record AreaTypeRow(String name) {
	}

	public record CategoryRow(String name, String code, Integer sortOrder, String areaType) {
	}

	public record PerformanceTypeRow(String name, String category, CleaningSchedule cleaningSchedule, boolean active,
			Integer estimatedDurationMinutes) {
	}

}
