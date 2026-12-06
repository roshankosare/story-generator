package com.sg.api.dto;

import com.sg.api.entity.StoryStatus;

import java.time.Instant;

public record StorySummaryResponse(
		Long id,
		String title,
		String premise,
		String genre,
		String tone,
		Integer wordCount,
		StoryStatus status,
		boolean hasPlot,
		Instant createdAt,
		Instant updatedAt
) {
}
