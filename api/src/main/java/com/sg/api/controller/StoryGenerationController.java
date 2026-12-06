package com.sg.api.controller;

import com.sg.api.dto.GeneratePlotRequest;
import com.sg.api.dto.GenerateStoryRequest;
import com.sg.api.dto.PlotResponse;
import com.sg.api.dto.RagDocumentResponse;
import com.sg.api.dto.RagReindexResponse;
import com.sg.api.service.StoryGenerationService;
import com.sg.api.service.StoryRagService;
import com.sg.api.service.StoryService;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/api/v1/stories/{storyId}")
public class StoryGenerationController {

	private final StoryGenerationService generationService;
	private final StoryService storyService;
	private final StoryRagService ragService;

	public StoryGenerationController(
			StoryGenerationService generationService,
			StoryService storyService,
			StoryRagService ragService) {
		this.generationService = generationService;
		this.storyService = storyService;
		this.ragService = ragService;
	}

	/**
	 * Streams story continuation tokens as SSE for fetch/ReadableStream frontend clients,
	 * retrieving relevant plot/character/lore/prose chunks within the 8K context budget.
	 */
	@PostMapping(value = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<Object>> streamStoryPost(
			@PathVariable Long storyId,
			@RequestBody(required = false) GenerateStoryRequest request) {
		GenerateStoryRequest effective = request != null
				? request
				: new GenerateStoryRequest(null, null, true, null, null, null, false);
		return generationService.streamStory(storyId, effective);
	}

	/**
	 * Streams story continuation tokens as SSE for native browser EventSource clients.
	 */
	@GetMapping(value = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<Object>> streamStoryGet(
			@PathVariable Long storyId,
			@RequestParam(required = false) String prompt,
			@RequestParam(required = false) String instructions,
			@RequestParam(defaultValue = "true") boolean useRag,
			@RequestParam(required = false) Integer topK,
			@RequestParam(required = false) Double temperature,
			@RequestParam(required = false) Integer maxTokens,
			@RequestParam(defaultValue = "false") boolean appendToStory) {
		GenerateStoryRequest request = new GenerateStoryRequest(
				prompt, instructions, useRag, topK, temperature, maxTokens, appendToStory);
		return generationService.streamStory(storyId, request);
	}

	@PostMapping("/plot/generate")
	public PlotResponse generatePlot(
			@PathVariable Long storyId,
			@RequestBody(required = false) GeneratePlotRequest request) {
		return generationService.generatePlot(storyId, request);
	}

	@PostMapping("/rag/reindex")
	public RagReindexResponse reindexRag(@PathVariable Long storyId) {
		return storyService.reindexStoryRag(storyId);
	}

	@GetMapping("/rag/search")
	public List<RagDocumentResponse> searchRag(
			@PathVariable Long storyId,
			@RequestParam String query,
			@RequestParam(required = false) Integer topK) {
		storyService.findStoryOrThrow(storyId);
		return ragService.search(storyId, query, topK);
	}
}
