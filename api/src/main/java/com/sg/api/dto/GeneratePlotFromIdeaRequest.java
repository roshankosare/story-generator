package com.sg.api.dto;

import jakarta.validation.constraints.NotBlank;

public record GeneratePlotFromIdeaRequest(
		@NotBlank(message = "A basic story idea is required") String idea,
		String title,
		String genre,
		String tone,
		String writingStyle,
		String targetAudience,
		Integer targetChapters,
		Double temperature,
		Integer maxTokens,
		Boolean saveStory
) {
}
