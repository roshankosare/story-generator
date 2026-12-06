package com.sg.api.controller;

import com.sg.api.dto.GeneratePlotFromIdeaRequest;
import com.sg.api.dto.GeneratedPlotFromIdeaResponse;
import com.sg.api.service.StoryGenerationService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/plots")
public class PlotController {

	private final StoryGenerationService generationService;

	public PlotController(StoryGenerationService generationService) {
		this.generationService = generationService;
	}

	/**
	 * Generates a structured plot (and optionally persists a new Story + Plot) from a user's basic idea.
	 */
	@PostMapping("/generate")
	public GeneratedPlotFromIdeaResponse generatePlotFromIdea(
			@Valid @RequestBody GeneratePlotFromIdeaRequest request) {
		return generationService.generatePlotFromIdea(request);
	}

	/**
	 * Streams plot generation tokens as SSE for fetch/ReadableStream frontend clients.
	 */
	@PostMapping(value = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<Object>> streamPlotFromIdeaPost(
			@Valid @RequestBody GeneratePlotFromIdeaRequest request) {
		return generationService.streamPlotFromIdea(request);
	}

	/**
	 * Streams plot generation tokens as SSE for native browser EventSource clients.
	 */
	@GetMapping(value = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<ServerSentEvent<Object>> streamPlotFromIdeaGet(
			@RequestParam String idea,
			@RequestParam(required = false) String title,
			@RequestParam(required = false) String genre,
			@RequestParam(required = false) String tone,
			@RequestParam(required = false) String writingStyle,
			@RequestParam(required = false) String targetAudience,
			@RequestParam(required = false) Integer targetChapters,
			@RequestParam(required = false) Double temperature,
			@RequestParam(required = false) Integer maxTokens) {
		if (idea == null || idea.isBlank()) {
			throw new IllegalArgumentException("A basic story idea is required");
		}
		GeneratePlotFromIdeaRequest request = new GeneratePlotFromIdeaRequest(
				idea, title, genre, tone, writingStyle, targetAudience, targetChapters, temperature, maxTokens, false);
		return generationService.streamPlotFromIdea(request);
	}
}
