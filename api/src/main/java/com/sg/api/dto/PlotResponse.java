package com.sg.api.dto;

import java.time.Instant;

public record PlotResponse(
		Long id,
		String summary,
		String centralConflict,
		String incitingIncident,
		String risingAction,
		String climax,
		String fallingAction,
		String resolution,
		String themes,
		String characters,
		String worldDetails,
		String plotBeats,
		Instant updatedAt
) {
}
