package com.sg.api.dto;

public record PlotRequest(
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
		String plotBeats
) {
}
