package com.soobr.lvimport.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningPerformanceTypeRepository extends JpaRepository<CleaningPerformanceType, Long> {

	List<CleaningPerformanceType> findAllByOrderByNameAsc();

}
