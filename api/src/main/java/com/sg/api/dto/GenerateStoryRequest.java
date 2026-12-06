package com.sg.api.dto;

public record GenerateStoryRequest(
		String prompt,
		String instructions,
		Boolean useRag,
		Integer topK,
		Double temperature,
		Integer maxTokens,
		Boolean appendToStory
) {
}
