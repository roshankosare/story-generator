package com.sg.api.service;

import com.sg.api.dto.PlotResponse;
import com.sg.api.dto.StoryResponse;
import com.sg.api.dto.StorySummaryResponse;
import com.sg.api.entity.Plot;
import com.sg.api.entity.Story;
import org.springframework.stereotype.Component;

@Component
public class StoryMapper {

	public StorySummaryResponse toSummaryResponse(Story story) {
		return new StorySummaryResponse(
				story.getId(),
				story.getTitle(),
				story.getPremise(),
				story.getGenre(),
				story.getTone(),
				story.getWordCount(),
				story.getStatus(),
				story.getPlot() != null,
				story.getCreatedAt(),
				story.getUpdatedAt()
		);
	}

	public StoryResponse toStoryResponse(Story story) {
		return new StoryResponse(
				story.getId(),
				story.getTitle(),
				story.getPremise(),
				story.getGenre(),
				story.getTone(),
				story.getWritingStyle(),
				story.getTargetAudience(),
				story.getContent(),
				story.getWordCount(),
				story.getStatus(),
				story.getPlot() != null ? toPlotResponse(story.getPlot()) : null,
				story.getCreatedAt(),
				story.getUpdatedAt()
		);
	}

	public PlotResponse toPlotResponse(Plot plot) {
		return new PlotResponse(
				plot.getId(),
				plot.getSummary(),
				plot.getCentralConflict(),
				plot.getIncitingIncident(),
				plot.getRisingAction(),
				plot.getClimax(),
				plot.getFallingAction(),
				plot.getResolution(),
				plot.getThemes(),
				plot.getCharacters(),
				plot.getWorldDetails(),
				plot.getPlotBeats(),
				plot.getUpdatedAt()
		);
	}
}
