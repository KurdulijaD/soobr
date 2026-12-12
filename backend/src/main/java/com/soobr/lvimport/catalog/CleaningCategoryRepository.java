package com.soobr.lvimport.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CleaningCategoryRepository extends JpaRepository<CleaningCategory, Long> {

	@Query("SELECT c FROM CleaningCategory c ORDER BY c.sortOrder ASC nulls LAST, c.name ASC")
	List<CleaningCategory> findAllInDisplayOrder();

}
