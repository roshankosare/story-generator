package com.sg.api.dto;

import java.util.Map;

public record RagDocumentResponse(
		String id,
		String content,
		Map<String, Object> metadata,
		Double score
) {
}
