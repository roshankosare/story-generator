package com.sg.api.dto;

public record GeneratedPlotFromIdeaResponse(
		Long storyId,
		String title,
		String premise,
		String genre,
		String tone,
		String writingStyle,
		String targetAudience,
		PlotResponse plot
) {
}
