package com.sg.api.service;

import com.sg.api.dto.PlotRequest;
import com.sg.api.dto.PlotResponse;
import com.sg.api.dto.RagReindexResponse;
import com.sg.api.dto.StoryResponse;
import com.sg.api.dto.StorySummaryResponse;
import com.sg.api.dto.StoryUpsertRequest;
import com.sg.api.entity.Plot;
import com.sg.api.entity.Story;
import com.sg.api.entity.StoryStatus;
import com.sg.api.exception.ResourceNotFoundException;
import com.sg.api.repository.PlotRepository;
import com.sg.api.repository.StoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StoryService {

	private final StoryRepository storyRepository;
	private final PlotRepository plotRepository;
	private final StoryRagService ragService;
	private final StoryMapper mapper;

	public StoryService(
			StoryRepository storyRepository,
			PlotRepository plotRepository,
			StoryRagService ragService,
			StoryMapper mapper) {
		this.storyRepository = storyRepository;
		this.plotRepository = plotRepository;
		this.ragService = ragService;
		this.mapper = mapper;
	}

	@Transactional
	public StoryResponse createStory(StoryUpsertRequest request) {
		Story story = new Story();
		applyStoryFields(story, request);
		Story saved = storyRepository.save(story);
		ragService.tryReindexStory(saved);
		return mapper.toStoryResponse(saved);
	}

	@Transactional(readOnly = true)
	public List<StorySummaryResponse> listStories() {
		return storyRepository.findAllByOrderByUpdatedAtDesc().stream()
				.map(mapper::toSummaryResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public StoryResponse getStory(Long storyId) {
		return mapper.toStoryResponse(findStoryOrThrow(storyId));
	}

	@Transactional
	public StoryResponse updateStory(Long storyId, StoryUpsertRequest request) {
		Story story = findStoryOrThrow(storyId);
		applyStoryFields(story, request);
		Story saved = storyRepository.save(story);
		ragService.tryReindexStory(saved);
		return mapper.toStoryResponse(saved);
	}

	@Transactional
	public void deleteStory(Long storyId) {
		Story story = findStoryOrThrow(storyId);
		storyRepository.delete(story);
		ragService.deleteStoryDocuments(storyId);
	}

	@Transactional
	public PlotResponse upsertPlot(Long storyId, PlotRequest request) {
		Story story = findStoryOrThrow(storyId);
		Plot plot = plotRepository.findByStoryId(storyId).orElseGet(() -> {
			Plot created = new Plot();
			created.setStory(story);
			story.setPlot(created);
			return created;
		});

		plot.setSummary(request.summary());
		plot.setCentralConflict(request.centralConflict());
		plot.setIncitingIncident(request.incitingIncident());
		plot.setRisingAction(request.risingAction());
		plot.setClimax(request.climax());
		plot.setFallingAction(request.fallingAction());
		plot.setResolution(request.resolution());
		plot.setThemes(request.themes());
		plot.setCharacters(request.characters());
		plot.setWorldDetails(request.worldDetails());
		plot.setPlotBeats(request.plotBeats());

		Plot saved = plotRepository.save(plot);
		ragService.tryReindexStory(story);
		return mapper.toPlotResponse(saved);
	}

	@Transactional
	public StoryResponse appendGeneratedContent(Long storyId, String generatedChunk) {
		Story story = findStoryOrThrow(storyId);
		String existing = story.getContent();
		String updated;
		if (existing == null || existing.isBlank()) {
			updated = generatedChunk.trim();
		}
		else {
			updated = existing.stripTrailing() + "\n\n" + generatedChunk.stripLeading();
		}
		story.setContent(updated);
		if (story.getStatus() == StoryStatus.DRAFT) {
			story.setStatus(StoryStatus.IN_PROGRESS);
		}
		Story saved = storyRepository.save(story);
		ragService.tryReindexStory(saved);
		return mapper.toStoryResponse(saved);
	}

	@Transactional(readOnly = true)
	public RagReindexResponse reindexStoryRag(Long storyId) {
		Story story = findStoryOrThrow(storyId);
		int count = ragService.reindexStory(story);
		return new RagReindexResponse(storyId, count);
	}

	@Transactional(readOnly = true)
	public Story findStoryOrThrow(Long storyId) {
		return storyRepository.findById(storyId)
				.orElseThrow(() -> new ResourceNotFoundException("Story not found with id: " + storyId));
	}

	private void applyStoryFields(Story story, StoryUpsertRequest request) {
		story.setTitle(request.title());
		story.setPremise(request.premise());
		story.setGenre(request.genre());
		story.setTone(request.tone());
		story.setWritingStyle(request.writingStyle());
		story.setTargetAudience(request.targetAudience());
		if (request.content() != null) {
			story.setContent(request.content());
		}
		if (request.status() != null) {
			story.setStatus(request.status());
		}
		else if (story.getStatus() == null) {
			story.setStatus(StoryStatus.DRAFT);
		}
	}
}
