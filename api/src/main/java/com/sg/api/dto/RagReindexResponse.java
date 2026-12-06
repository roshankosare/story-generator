package com.sg.api.dto;

public record RagReindexResponse(
		Long storyId,
		int indexedDocuments
) {
}
