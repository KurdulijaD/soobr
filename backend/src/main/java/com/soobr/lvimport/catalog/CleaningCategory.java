package com.soobr.lvimport.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CleaningCategory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String code;

	private Integer sortOrder;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cleaning_area_type_id")
	private CleaningAreaType areaType;

	public CleaningCategory(String name, String code, Integer sortOrder, CleaningAreaType areaType) {
		this.name = name;
		this.code = code;
		this.sortOrder = sortOrder;
		this.areaType = areaType;
	}

}
