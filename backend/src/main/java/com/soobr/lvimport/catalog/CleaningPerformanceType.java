package com.soobr.lvimport.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
public class CleaningPerformanceType {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "cleaning_category_id")
	private CleaningCategory category;

	@Enumerated(EnumType.STRING)
	private CleaningSchedule cleaningSchedule;

	private boolean active;

	private Integer estimatedDurationMinutes;

	public CleaningPerformanceType(String name, CleaningCategory category, CleaningSchedule cleaningSchedule,
			boolean active, Integer estimatedDurationMinutes) {
		this.name = name;
		this.category = category;
		this.cleaningSchedule = cleaningSchedule;
		this.active = active;
		this.estimatedDurationMinutes = estimatedDurationMinutes;
	}

}
