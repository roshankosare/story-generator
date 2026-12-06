package com.sg.api.service;

import com.sg.api.dto.RagDocumentResponse;
import com.sg.api.entity.Plot;
import com.sg.api.entity.Story;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StoryRagService {

	private static final Logger log = LoggerFactory.getLogger(StoryRagService.class);

	public record RagRetrievalResult(
			List<RagDocumentResponse> documents,
			String formattedContext,
			int totalTokens) {
	}

	private final SimpleVectorStore vectorStore;
	private final TokenTextSplitter textSplitter;
	private final TokenCountEstimator tokenEstimator;
	private final String storePath;
	private final int defaultTopK;
	private final double defaultSimilarityThreshold;

	public StoryRagService(
			SimpleVectorStore vectorStore,
			TokenTextSplitter textSplitter,
			TokenCountEstimator tokenEstimator,
			@Value("${app.rag.store-path:./data/vector-store.json}") String storePath,
			@Value("${app.rag.top-k:8}") int defaultTopK,
			@Value("${app.rag.similarity-threshold:0.50}") double defaultSimilarityThreshold) {
		this.vectorStore = vectorStore;
		this.textSplitter = textSplitter;
		this.tokenEstimator = tokenEstimator;
		this.storePath = storePath;
		this.defaultTopK = defaultTopK;
		this.defaultSimilarityThreshold = defaultSimilarityThreshold;
	}

	public int reindexStory(Story story) {
		deleteStoryDocuments(story.getId());
		List<Document> sourceDocs = buildSourceDocuments(story);
		if (sourceDocs.isEmpty()) {
			return 0;
		}
		List<Document> chunks = textSplitter.split(sourceDocs);
		List<Document> indexedChunks = new ArrayList<>(chunks.size());
		for (int i = 0; i < chunks.size(); i++) {
			Document chunk = chunks.get(i);
			Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
			metadata.put("chunkIndex", i);
			indexedChunks.add(new Document(
					deterministicChunkId(story.getId(), i),
					chunk.getText(),
					metadata));
		}
		vectorStore.add(indexedChunks);
		persistStore();
		return indexedChunks.size();
	}

	public boolean tryReindexStory(Story story) {
		try {
			reindexStory(story);
			return true;
		} catch (Exception ex) {
			log.warn("Skipping automatic RAG indexing for story {} (embedding server may be unavailable): {}",
					story.getId(), ex.getMessage());
			return false;
		}
	}

	public void deleteStoryDocuments(Long storyId) {
		try {
			vectorStore.delete(storyFilter(storyId));
			persistStore();
		} catch (Exception ex) {
			log.warn("Failed to delete RAG documents for story {}: {}", storyId, ex.getMessage());
		}
	}

	public List<RagDocumentResponse> search(Long storyId, String query, Integer topKOverride) {
		int topK = (topKOverride != null && topKOverride > 0) ? topKOverride : defaultTopK;
		SearchRequest request = SearchRequest.builder()
				.query(query)
				.topK(topK)
				.similarityThreshold(defaultSimilarityThreshold)
				.filterExpression(storyFilter(storyId))
				.build();
		List<Document> docs = vectorStore.similaritySearch(request);
		return docs.stream()
				.map(doc -> new RagDocumentResponse(doc.getId(), doc.getText(), doc.getMetadata(), doc.getScore()))
				.toList();
	}

	/**
	 * Retrieves relevant plot, character, lore, and past story chunks within the
	 * remaining 8K token budget.
	 */
	public RagRetrievalResult retrieveWithinBudget(Long storyId, String query, Integer topKOverride, int maxRagTokens) {
		if (maxRagTokens <= 0 || query == null || query.isBlank()) {
			return new RagRetrievalResult(List.of(), "", 0);
		}
		List<RagDocumentResponse> candidates;
		try {
			candidates = search(storyId, query, topKOverride);
		} catch (Exception ex) {
			log.warn("RAG retrieval skipped for story {} (embedding lookup failed): {}", storyId, ex.getMessage());
			return new RagRetrievalResult(List.of(), "", 0);
		}

		List<RagDocumentResponse> selected = new ArrayList<>();
		StringBuilder context = new StringBuilder();
		int usedTokens = 0;

		for (RagDocumentResponse doc : candidates) {
			String section = String.valueOf(doc.metadata().getOrDefault("section", "CONTEXT"));
			String entry = "[" + section + "]\n" + doc.content().trim() + "\n\n";
			int entryTokens = tokenEstimator.estimate(entry);
			if (usedTokens + entryTokens > maxRagTokens) {
				break;
			}
			selected.add(doc);
			context.append(entry);
			usedTokens += entryTokens;
		}

		return new RagRetrievalResult(selected, context.toString().trim(), usedTokens);
	}

	private List<Document> buildSourceDocuments(Story story) {
		List<Document> docs = new ArrayList<>();
		String storyId = story.getId().toString();

		String overview = """
				Story Title: %s
				Genre: %s
				Tone: %s
				Writing Style: %s
				Target Audience: %s
				Premise: %s
				""".formatted(
				nullToEmpty(story.getTitle()),
				nullToEmpty(story.getGenre()),
				nullToEmpty(story.getTone()),
				nullToEmpty(story.getWritingStyle()),
				nullToEmpty(story.getTargetAudience()),
				nullToEmpty(story.getPremise())).trim();
		if (!overview.isBlank()) {
			docs.add(new Document(overview, Map.of("storyId", storyId, "section", "OVERVIEW")));
		}

		Plot plot = story.getPlot();
		if (plot != null) {
			String plotArc = buildPlotArcText(plot);
			if (!plotArc.isBlank()) {
				docs.add(new Document(plotArc, Map.of("storyId", storyId, "section", "PLOT_ARC")));
			}
			if (hasText(plot.getCharacters())) {
				docs.add(new Document(
						"Characters:\n" + plot.getCharacters().trim(),
						Map.of("storyId", storyId, "section", "CHARACTERS")));
			}
			if (hasText(plot.getWorldDetails())) {
				docs.add(new Document(
						"World & Lore Details:\n" + plot.getWorldDetails().trim(),
						Map.of("storyId", storyId, "section", "WORLD_LORE")));
			}
			if (hasText(plot.getPlotBeats())) {
				docs.add(new Document(
						"Plot Beats:\n" + plot.getPlotBeats().trim(),
						Map.of("storyId", storyId, "section", "PLOT_BEATS")));
			}
		}

		if (hasText(story.getContent())) {
			docs.add(new Document(
					story.getContent().trim(),
					Map.of("storyId", storyId, "section", "STORY_PROSE")));
		}

		return docs;
	}

	private String buildPlotArcText(Plot plot) {
		StringBuilder sb = new StringBuilder();
		appendLine(sb, "Summary", plot.getSummary());
		appendLine(sb, "Central Conflict", plot.getCentralConflict());
		appendLine(sb, "Inciting Incident", plot.getIncitingIncident());
		appendLine(sb, "Rising Action", plot.getRisingAction());
		appendLine(sb, "Climax", plot.getClimax());
		appendLine(sb, "Falling Action", plot.getFallingAction());
		appendLine(sb, "Resolution", plot.getResolution());
		appendLine(sb, "Themes", plot.getThemes());
		return sb.toString().trim();
	}

	private void appendLine(StringBuilder sb, String label, String value) {
		if (hasText(value)) {
			sb.append(label).append(": ").append(value.trim()).append("\n");
		}
	}

	private synchronized void persistStore() {
		File storeFile = new File(storePath);
		File parent = storeFile.getParentFile();
		if (parent != null && !parent.exists()) {
			parent.mkdirs();
		}
		vectorStore.save(storeFile);
	}

	private Filter.Expression storyFilter(Long storyId) {
		return new FilterExpressionBuilder().eq("storyId", storyId.toString()).build();
	}

	private String deterministicChunkId(Long storyId, int chunkIndex) {
		String key = "story:" + storyId + ":chunk:" + chunkIndex;
		return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private String nullToEmpty(String value) {
		return value != null ? value : "";
	}
}
