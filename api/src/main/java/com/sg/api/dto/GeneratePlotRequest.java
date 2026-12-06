package com.sg.api.dto;

public record GeneratePlotRequest(
		String instructions,
		Integer targetChapters,
		Boolean useRag
) {
}
