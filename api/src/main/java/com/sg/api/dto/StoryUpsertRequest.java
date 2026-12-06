package com.sg.api.dto;

import com.sg.api.entity.StoryStatus;
import jakarta.validation.constraints.NotBlank;

public record StoryUpsertRequest(
		@NotBlank(message = "Story title is required") String title,
		String premise,
		String genre,
		String tone,
		String writingStyle,
		String targetAudience,
		String content,
		StoryStatus status
) {
}
