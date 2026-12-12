package com.soobr.lvimport.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;

public interface CleaningAreaTypeRepository extends JpaRepository<CleaningAreaType, Long> {

	List<CleaningAreaType> findAllByOrderByNameAsc();

	// Held until the transaction ends. Other writers wait for it, plain reads don't.
	@Modifying
	@NativeQuery("lock table cleaning_area_type in exclusive mode")
	void lockTable();

}
