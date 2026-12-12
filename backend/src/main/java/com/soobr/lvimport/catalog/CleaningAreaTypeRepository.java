package com.soobr.lvimport.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningAreaTypeRepository extends JpaRepository<CleaningAreaType, Long> {

	List<CleaningAreaType> findAllByOrderByNameAsc();

}
