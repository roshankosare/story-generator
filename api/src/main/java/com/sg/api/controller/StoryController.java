package com.sg.api.controller;

import com.sg.api.dto.PlotRequest;
import com.sg.api.dto.PlotResponse;
import com.sg.api.dto.StoryResponse;
import com.sg.api.dto.StorySummaryResponse;
import com.sg.api.dto.StoryUpsertRequest;
import com.sg.api.service.StoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/stories")
public class StoryController {

	private final StoryService storyService;

	public StoryController(StoryService storyService) {
		this.storyService = storyService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public StoryResponse createStory(@Valid @RequestBody StoryUpsertRequest request) {
		return storyService.createStory(request);
	}

	@GetMapping
	public List<StorySummaryResponse> listStories() {
		return storyService.listStories();
	}

	@GetMapping("/{storyId}")
	public StoryResponse getStory(@PathVariable Long storyId) {
		return storyService.getStory(storyId);
	}

	@PutMapping("/{storyId}")
	public StoryResponse updateStory(@PathVariable Long storyId, @Valid @RequestBody StoryUpsertRequest request) {
		return storyService.updateStory(storyId, request);
	}

	@DeleteMapping("/{storyId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteStory(@PathVariable Long storyId) {
		storyService.deleteStory(storyId);
	}

	@PutMapping("/{storyId}/plot")
	public PlotResponse upsertPlot(@PathVariable Long storyId, @Valid @RequestBody PlotRequest request) {
		return storyService.upsertPlot(storyId, request);
	}
}
