package com.sg.api.dto;

import com.sg.api.entity.StoryStatus;

import java.time.Instant;

public record StoryResponse(
		Long id,
		String title,
		String premise,
		String genre,
		String tone,
		String writingStyle,
		String targetAudience,
		String content,
		Integer wordCount,
		StoryStatus status,
		PlotResponse plot,
		Instant createdAt,
		Instant updatedAt
) {
}
