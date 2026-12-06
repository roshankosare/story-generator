package com.sg.api.service;

import com.sg.api.dto.GeneratePlotFromIdeaRequest;
import com.sg.api.dto.GeneratePlotRequest;
import com.sg.api.dto.GenerateStoryRequest;
import com.sg.api.dto.GeneratedPlotFromIdeaResponse;
import com.sg.api.dto.PlotRequest;
import com.sg.api.dto.PlotResponse;
import com.sg.api.dto.StoryResponse;
import com.sg.api.dto.StoryUpsertRequest;
import com.sg.api.entity.Plot;
import com.sg.api.entity.Story;
import com.sg.api.entity.StoryStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Map;

@Service
public class StoryGenerationService {

	private static final Logger log = LoggerFactory.getLogger(StoryGenerationService.class);

	public record StreamTokenEvent(String token) {
	}

	public record StreamDoneEvent(
			Long storyId,
			boolean saved,
			Integer wordCount,
			int inputTokensEstimated,
			int outputTokensBudget,
			int ragChunksUsed
	) {
	}

	public record StreamErrorEvent(String message) {
	}

	private record StoryPromptSnapshot(
			Long storyId,
			String title,
			String genre,
			String tone,
			String writingStyle,
			String targetAudience,
			String premise,
			String content,
			String plotSummary,
			String centralConflict
	) {
	}

	private record PlotPromptContext(
			String title,
			String genre,
			String tone,
			String writingStyle,
			String targetAudience,
			String premise,
			String existingPlotCharacters,
			String existingWorldDetails
	) {
	}

	private record GeneratedIdeaDraft(
			String suggestedTitle,
			String premise,
			String genre,
			String tone,
			PlotRequest plot
	) {
	}

	private final ChatClient storyChatClient;
	private final StoryService storyService;
	private final StoryRagService ragService;
	private final TokenCountEstimator tokenEstimator;
	private final ObjectMapper objectMapper;
	private final TransactionTemplate readOnlyTx;

	private final int contextWindowTokens;
	private final int defaultMaxOutputTokens;
	private final int safetyMarginTokens;
	private final int recentStoryTokens;
	private final int ragBudgetTokens;

	public StoryGenerationService(
			ChatClient storyChatClient,
			StoryService storyService,
			StoryRagService ragService,
			TokenCountEstimator tokenEstimator,
			ObjectMapper objectMapper,
			PlatformTransactionManager transactionManager,
			@Value("${app.llm.context-window-tokens:8192}") int contextWindowTokens,
			@Value("${app.llm.default-max-output-tokens:1536}") int defaultMaxOutputTokens,
			@Value("${app.llm.safety-margin-tokens:256}") int safetyMarginTokens,
			@Value("${app.llm.recent-story-tokens:650}") int recentStoryTokens,
			@Value("${app.llm.rag-budget-tokens:2500}") int ragBudgetTokens) {
		this.storyChatClient = storyChatClient;
		this.storyService = storyService;
		this.ragService = ragService;
		this.tokenEstimator = tokenEstimator;
		this.objectMapper = objectMapper;
		this.readOnlyTx = new TransactionTemplate(transactionManager);
		this.readOnlyTx.setReadOnly(true);
		this.contextWindowTokens = contextWindowTokens;
		this.defaultMaxOutputTokens = defaultMaxOutputTokens;
		this.safetyMarginTokens = safetyMarginTokens;
		this.recentStoryTokens = recentStoryTokens;
		this.ragBudgetTokens = ragBudgetTokens;
	}

	public Flux<ServerSentEvent<Object>> streamStory(Long storyId, GenerateStoryRequest request) {
		StoryPromptSnapshot snapshot = loadStorySnapshot(storyId);
		boolean useRag = request.useRag() == null || request.useRag();
		boolean appendToStory = Boolean.TRUE.equals(request.appendToStory());

		int outputBudget = resolveOutputBudget(request.maxTokens());
		int inputBudget = Math.max(1024, contextWindowTokens - outputBudget - safetyMarginTokens);

		String systemPrompt = buildStorySystemPrompt(snapshot);
		String taskSection = buildTaskSection(request);

		int usedTokens = tokenEstimator.estimate(systemPrompt) + tokenEstimator.estimate(taskSection);
		int remaining = Math.max(0, inputBudget - usedTokens);

		StringBuilder userPrompt = new StringBuilder();

		// 1. Compact Plot anchor (summary + conflict)
		String plotAnchor = buildPlotAnchor(snapshot);
		if (!plotAnchor.isBlank() && remaining > 0) {
			int anchorBudget = Math.min(600, remaining / 4 + 150);
			String fittedAnchor = trimToTokenLimitFromStart(plotAnchor, Math.min(anchorBudget, remaining));
			if (!fittedAnchor.isBlank()) {
				userPrompt.append("## Story Plot Anchor\n").append(fittedAnchor).append("\n\n");
				int tokens = tokenEstimator.estimate("## Story Plot Anchor\n" + fittedAnchor + "\n\n");
				usedTokens += tokens;
				remaining = Math.max(0, inputBudget - usedTokens);
			}
		}

		// 2. Retrieved RAG context (relevant characters, world lore, plot beats, past scenes for what user wants to write next)
		int ragChunksUsed = 0;
		if (useRag && remaining > 0) {
			String ragQuery = buildRagQuery(snapshot, request);
			int tailReservation = hasText(snapshot.content()) ? Math.min(recentStoryTokens, remaining / 2) : 0;
			int maxRagForPrompt = Math.min(ragBudgetTokens, Math.max(0, remaining - tailReservation));
			StoryRagService.RagRetrievalResult rag = ragService.retrieveWithinBudget(
					storyId, ragQuery, request.topK(), maxRagForPrompt);
			if (!rag.formattedContext().isBlank()) {
				String block = "## Retrieved Story Context (Characters, Lore, Plot & Past Scenes)\n"
						+ rag.formattedContext() + "\n\n";
				userPrompt.append(block);
				ragChunksUsed = rag.documents().size();
				usedTokens += tokenEstimator.estimate(block);
				remaining = Math.max(0, inputBudget - usedTokens);
			}
		}

		// 3. Recent story prose tail for seamless continuation
		if (hasText(snapshot.content()) && remaining > 0) {
			int tailBudget = Math.min(recentStoryTokens, remaining);
			String tail = extractTailWithinTokens(snapshot.content(), tailBudget);
			if (!tail.isBlank()) {
				String block = "## Recent Story Text (Continue Seamlessly From Here)\n" + tail + "\n\n";
				userPrompt.append(block);
				usedTokens += tokenEstimator.estimate(block);
			}
		}

		userPrompt.append(taskSection);

		final int estimatedInputTokens = usedTokens;
		final int finalRagChunksUsed = ragChunksUsed;

		ChatClient.ChatClientRequestSpec promptSpec = applyOptions(
				storyChatClient.prompt()
						.system(systemPrompt)
						.user(userPrompt.toString()),
				request.temperature(),
				outputBudget
		);

		StringBuilder accumulated = new StringBuilder();

		Flux<ServerSentEvent<Object>> tokenFlux = promptSpec.stream()
				.content()
				.filter(chunk -> chunk != null && !chunk.isEmpty())
				.map(token -> {
					if (appendToStory) {
						accumulated.append(token);
					}
					return ServerSentEvent.<Object>builder(new StreamTokenEvent(token))
							.event("token")
							.build();
				});

		Mono<ServerSentEvent<Object>> doneMono = Mono.fromCallable(() -> {
			boolean saved = false;
			Integer wordCount = null;
			if (appendToStory && !accumulated.isEmpty()) {
				StoryResponse updated = storyService.appendGeneratedContent(storyId, accumulated.toString());
				saved = true;
				wordCount = updated.wordCount();
			}
			return ServerSentEvent.<Object>builder(new StreamDoneEvent(
					storyId, saved, wordCount, estimatedInputTokens, outputBudget, finalRagChunksUsed))
					.event("done")
					.build();
		});

		return withErrorHandling(tokenFlux.concatWith(doneMono), "story " + storyId);
	}

	public PlotResponse generatePlot(Long storyId, GeneratePlotRequest request) {
		PlotPromptContext ctx = readOnlyTx.execute(status -> {
			Story story = storyService.findStoryOrThrow(storyId);
			Plot existing = story.getPlot();
			return new PlotPromptContext(
					safe(story.getTitle()),
					safe(story.getGenre()),
					safe(story.getTone()),
					safe(story.getWritingStyle()),
					safe(story.getTargetAudience()),
					safe(story.getPremise()),
					existing != null ? safe(existing.getCharacters()) : "",
					existing != null ? safe(existing.getWorldDetails()) : ""
			);
		});

		boolean useRag = request == null || request.useRag() == null || request.useRag();
		int targetChapters = (request != null && request.targetChapters() != null && request.targetChapters() > 0)
				? request.targetChapters()
				: 5;
		String extraInstructions = (request != null && request.instructions() != null)
				? request.instructions()
				: "";

		int outputBudget = resolveOutputBudget(null);
		String ragExtra = "";
		if (useRag) {
			StoryRagService.RagRetrievalResult rag = ragService.retrieveWithinBudget(
					storyId,
					ctx.title() + " " + ctx.premise() + " " + extraInstructions,
					null,
					1200
			);
			if (!rag.formattedContext().isBlank()) {
				ragExtra = "\nRelevant Lore & Context:\n" + rag.formattedContext() + "\n";
			}
		}

		String prompt = """
				Create a detailed, cohesive narrative plot (including characters, worldDetails, and plotBeats) for the following story:
				Title: %s
				Genre: %s
				Tone: %s
				Writing Style: %s
				Target Audience: %s
				Premise: %s
				Existing Characters: %s
				Existing World Details: %s
				%s
				Target number of plot beats: %d
				Additional instructions: %s

				Return structured fields: summary, centralConflict, incitingIncident, risingAction, climax,
				fallingAction, resolution, themes, characters (concise character profiles), worldDetails (key locations, rules, lore),
				and plotBeats (numbered beat-by-beat scene outline).
				""".formatted(
				ctx.title(),
				ctx.genre(),
				ctx.tone(),
				ctx.writingStyle(),
				ctx.targetAudience(),
				ctx.premise(),
				ctx.existingPlotCharacters(),
				ctx.existingWorldDetails(),
				ragExtra,
				targetChapters,
				extraInstructions
		);

		PlotRequest generated = callForStructuredJson(prompt, null, outputBudget, PlotRequest.class);
		return storyService.upsertPlot(storyId, generated);
	}

	public GeneratedPlotFromIdeaResponse generatePlotFromIdea(GeneratePlotFromIdeaRequest request) {
		int targetChapters = (request.targetChapters() != null && request.targetChapters() > 0)
				? request.targetChapters()
				: 5;
		int outputBudget = resolveOutputBudget(request.maxTokens());

		GeneratedIdeaDraft draft = callForStructuredJson(
				buildIdeaPlotPrompt(request, targetChapters, true),
				request.temperature(),
				outputBudget,
				GeneratedIdeaDraft.class
		);

		String resolvedTitle = hasText(request.title()) ? request.title()
				: (draft != null && hasText(draft.suggestedTitle()) ? draft.suggestedTitle() : "Untitled Story");
		String resolvedPremise = (draft != null && hasText(draft.premise())) ? draft.premise() : request.idea();
		String resolvedGenre = hasText(request.genre()) ? request.genre()
				: (draft != null ? draft.genre() : null);
		String resolvedTone = hasText(request.tone()) ? request.tone()
				: (draft != null ? draft.tone() : null);
		PlotRequest plotReq = (draft != null && draft.plot() != null)
				? draft.plot()
				: new PlotRequest(resolvedPremise, null, null, null, null, null, null, null, null, null, null);

		if (Boolean.TRUE.equals(request.saveStory())) {
			StoryResponse created = storyService.createStory(new StoryUpsertRequest(
					resolvedTitle,
					resolvedPremise,
					resolvedGenre,
					resolvedTone,
					request.writingStyle(),
					request.targetAudience(),
					null,
					StoryStatus.DRAFT
			));
			PlotResponse savedPlot = storyService.upsertPlot(created.id(), plotReq);
			return new GeneratedPlotFromIdeaResponse(
					created.id(),
					resolvedTitle,
					resolvedPremise,
					resolvedGenre,
					resolvedTone,
					request.writingStyle(),
					request.targetAudience(),
					savedPlot
			);
		}

		return new GeneratedPlotFromIdeaResponse(
				null,
				resolvedTitle,
				resolvedPremise,
				resolvedGenre,
				resolvedTone,
				request.writingStyle(),
				request.targetAudience(),
				toUnsavedPlotResponse(plotReq)
		);
	}

	public Flux<ServerSentEvent<Object>> streamPlotFromIdea(GeneratePlotFromIdeaRequest request) {
		int targetChapters = (request.targetChapters() != null && request.targetChapters() > 0)
				? request.targetChapters()
				: 5;
		int outputBudget = resolveOutputBudget(request.maxTokens());
		String prompt = trimToTokenLimitFromStart(
				buildIdeaPlotPrompt(request, targetChapters, false),
				contextWindowTokens - outputBudget - safetyMarginTokens
		);

		ChatClient.ChatClientRequestSpec spec = applyOptions(
				storyChatClient.prompt()
						.system("You are an expert story architect. Develop clear, compelling plots with characters, world details, and ordered beats from a basic idea.")
						.user(prompt),
				request.temperature(),
				outputBudget
		);

		Flux<ServerSentEvent<Object>> tokenFlux = spec.stream()
				.content()
				.filter(chunk -> chunk != null && !chunk.isEmpty())
				.map(token -> ServerSentEvent.<Object>builder(new StreamTokenEvent(token))
						.event("token")
						.build());

		Mono<ServerSentEvent<Object>> doneMono = Mono.just(
				ServerSentEvent.<Object>builder(new StreamDoneEvent(
						null, false, null, tokenEstimator.estimate(prompt), outputBudget, 0))
						.event("done")
						.build()
		);

		return withErrorHandling(tokenFlux.concatWith(doneMono), "plot idea");
	}

	private StoryPromptSnapshot loadStorySnapshot(Long storyId) {
		return readOnlyTx.execute(status -> {
			Story story = storyService.findStoryOrThrow(storyId);
			Plot plot = story.getPlot();
			return new StoryPromptSnapshot(
					story.getId(),
					safe(story.getTitle()),
					safe(story.getGenre()),
					safe(story.getTone()),
					safe(story.getWritingStyle()),
					safe(story.getTargetAudience()),
					safe(story.getPremise()),
					safe(story.getContent()),
					plot != null ? safe(plot.getSummary()) : "",
					plot != null ? safe(plot.getCentralConflict()) : ""
			);
		});
	}

	private String buildStorySystemPrompt(StoryPromptSnapshot snapshot) {
		return """
				You are writing fiction for "%s".
				Genre: %s | Tone: %s | Style: %s | Audience: %s
				Premise: %s

				Stay strictly consistent with the retrieved characters, world lore, plot details, and recent prose.
				Write vivid narrative prose directly without meta-commentary.
				""".formatted(
				snapshot.title(),
				snapshot.genre(),
				snapshot.tone(),
				snapshot.writingStyle(),
				snapshot.targetAudience(),
				snapshot.premise()
		);
	}

	private String buildTaskSection(GenerateStoryRequest request) {
		StringBuilder sb = new StringBuilder("## What To Write Next\n");
		if (hasText(request.prompt())) {
			sb.append("Direction: ").append(request.prompt().trim()).append("\n");
		}
		else {
			sb.append("Direction: Continue the story naturally following the next logical plot beat.\n");
		}
		if (hasText(request.instructions())) {
			sb.append("Instructions: ").append(request.instructions().trim()).append("\n");
		}
		return sb.toString();
	}

	private String buildPlotAnchor(StoryPromptSnapshot snapshot) {
		StringBuilder sb = new StringBuilder();
		if (hasText(snapshot.plotSummary())) {
			sb.append("Summary: ").append(snapshot.plotSummary().trim()).append("\n");
		}
		if (hasText(snapshot.centralConflict())) {
			sb.append("Central Conflict: ").append(snapshot.centralConflict().trim()).append("\n");
		}
		return sb.toString().trim();
	}

	private String buildRagQuery(StoryPromptSnapshot snapshot, GenerateStoryRequest request) {
		StringBuilder q = new StringBuilder();
		if (hasText(request.prompt())) {
			q.append(request.prompt().trim()).append(" ");
		}
		if (hasText(request.instructions())) {
			q.append(request.instructions().trim()).append(" ");
		}
		if (q.isEmpty()) {
			q.append(snapshot.title()).append(" ").append(snapshot.premise());
		}
		return q.toString().trim();
	}

	private String buildIdeaPlotPrompt(GeneratePlotFromIdeaRequest request, int targetChapters, boolean structured) {
		String base = """
				Develop a cohesive narrative plot from this basic story idea:
				Idea: %s
				Preferred Title: %s
				Genre: %s
				Tone: %s
				Writing Style: %s
				Target Audience: %s
				Target number of plot beats: %d
				""".formatted(
				safe(request.idea()),
				safe(request.title()),
				safe(request.genre()),
				safe(request.tone()),
				safe(request.writingStyle()),
				safe(request.targetAudience()),
				targetChapters
		);
		if (structured) {
			return base + """

					Return suggestedTitle, premise, genre, tone, and plot (containing summary, centralConflict,
					incitingIncident, risingAction, climax, fallingAction, resolution, themes,
					characters [main & supporting character profiles], worldDetails [locations, rules, lore],
					and plotBeats [numbered beat-by-beat outline]).
					""";
		}
		return base + """

				Provide:
				1. Suggested Title & Refined Premise
				2. Characters & World Details
				3. Story Arc (Central Conflict, Inciting Incident, Rising Action, Climax, Falling Action, Resolution)
				4. Ordered Plot Beats (%d beats across Acts I, II, and III)
				""".formatted(targetChapters);
	}

	private PlotResponse toUnsavedPlotResponse(PlotRequest req) {
		return new PlotResponse(
				null,
				req.summary(),
				req.centralConflict(),
				req.incitingIncident(),
				req.risingAction(),
				req.climax(),
				req.fallingAction(),
				req.resolution(),
				req.themes(),
				req.characters(),
				req.worldDetails(),
				req.plotBeats(),
				null
		);
	}

	private int resolveOutputBudget(Integer requestedMaxTokens) {
		int maxAllowedOutput = Math.max(256, contextWindowTokens - 2048);
		int desired = (requestedMaxTokens != null && requestedMaxTokens > 0)
				? requestedMaxTokens
				: defaultMaxOutputTokens;
		return Math.min(desired, maxAllowedOutput);
	}

	private String extractTailWithinTokens(String text, int maxTokens) {
		if (!hasText(text) || maxTokens <= 0) {
			return "";
		}
		if (tokenEstimator.estimate(text) <= maxTokens) {
			return text.trim();
		}
		// Binary search start index to fit within maxTokens cleanly, aligned to whitespace
		int low = 0;
		int high = text.length();
		while (low < high) {
			int mid = (low + high) / 2;
			String candidate = text.substring(mid);
			if (tokenEstimator.estimate(candidate) <= maxTokens) {
				high = mid;
			}
			else {
				low = mid + 1;
			}
		}
		int start = Math.min(low, text.length());
		while (start < text.length() && !Character.isWhitespace(text.charAt(start))) {
			start++;
		}
		return text.substring(start).trim();
	}

	private String trimToTokenLimitFromStart(String text, int maxTokens) {
		if (!hasText(text) || maxTokens <= 0) {
			return "";
		}
		if (tokenEstimator.estimate(text) <= maxTokens) {
			return text.trim();
		}
		int low = 0;
		int high = text.length();
		while (low < high) {
			int mid = (low + high + 1) / 2;
			String candidate = text.substring(0, mid);
			if (tokenEstimator.estimate(candidate) <= maxTokens) {
				low = mid;
			}
			else {
				high = mid - 1;
			}
		}
		return text.substring(0, low).trim();
	}

	private ChatClient.ChatClientRequestSpec applyOptions(
			ChatClient.ChatClientRequestSpec spec, Double temperature, Integer maxTokens) {
		ChatOptions.Builder<?> builder = ChatOptions.builder();
		boolean hasOption = false;
		if (temperature != null) {
			builder.temperature(temperature);
			hasOption = true;
		}
		if (maxTokens != null && maxTokens > 0) {
			builder.maxTokens(maxTokens);
			hasOption = true;
		}
		return hasOption ? spec.options(builder) : spec;
	}

	private Flux<ServerSentEvent<Object>> withErrorHandling(Flux<ServerSentEvent<Object>> stream, String label) {
		return stream.onErrorResume(ex -> {
			log.error("Error streaming {} from llama.cpp: {}", label, ex.getMessage(), ex);
			return Flux.just(ServerSentEvent.<Object>builder(new StreamErrorEvent(ex.getMessage()))
					.event("error")
					.build());
		});
	}

	private <T> T callForStructuredJson(
			String basePrompt, Double temperature, int outputBudget, Class<T> targetType) {
		String schemaHint = targetType == GeneratedIdeaDraft.class
				? """
				{
				  "suggestedTitle": "string",
				  "premise": "string",
				  "genre": "string",
				  "tone": "string",
				  "plot": {
				    "summary": "1-2 sentences",
				    "centralConflict": "1 sentence",
				    "incitingIncident": "1 sentence",
				    "risingAction": "1-2 sentences",
				    "climax": "1 sentence",
				    "fallingAction": "1 sentence",
				    "resolution": "1 sentence",
				    "themes": "comma-separated themes",
				    "characters": "concise character profiles",
				    "worldDetails": "concise key locations and lore",
				    "plotBeats": "numbered beat-by-beat outline"
				  }
				}
				"""
				: """
				{
				  "summary": "1-2 sentences",
				  "centralConflict": "1 sentence",
				  "incitingIncident": "1 sentence",
				  "risingAction": "1-2 sentences",
				  "climax": "1 sentence",
				  "fallingAction": "1 sentence",
				  "resolution": "1 sentence",
				  "themes": "comma-separated themes",
				  "characters": "concise character profiles",
				  "worldDetails": "concise key locations and lore",
				  "plotBeats": "numbered beat-by-beat outline"
				}
				""";

		String fullPrompt = trimToTokenLimitFromStart(
				basePrompt + "\n\nKeep each field concise (1-2 sentences). Return ONLY a valid JSON object matching:\n"
						+ schemaHint,
				contextWindowTokens - outputBudget - safetyMarginTokens
		);

		OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
				.responseFormat(OpenAiChatModel.ResponseFormat.builder()
						.type(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT)
						.build())
				.maxTokens(outputBudget);
		if (temperature != null) {
			optionsBuilder.temperature(temperature);
		}

		String raw = storyChatClient.prompt()
				.system("You are a story architect. Output ONLY a single valid JSON object.")
				.user(fullPrompt)
				.options(optionsBuilder)
				.call()
				.content();

		String cleaned = extractJsonObject(raw);
		JsonNode tree = objectMapper.readTree(cleaned);
		normalizePlotStringFields(tree);
		return objectMapper.treeToValue(tree, targetType);
	}

	private String extractJsonObject(String raw) {
		if (raw == null) {
			throw new IllegalStateException("LLM returned an empty response");
		}
		String trimmed = raw.trim();
		if (trimmed.startsWith("```")) {
			int firstNewline = trimmed.indexOf('\n');
			if (firstNewline != -1) {
				trimmed = trimmed.substring(firstNewline + 1);
			}
			int lastFence = trimmed.lastIndexOf("```");
			if (lastFence != -1) {
				trimmed = trimmed.substring(0, lastFence);
			}
		}
		int start = trimmed.indexOf('{');
		int end = trimmed.lastIndexOf('}');
		if (start != -1 && end > start) {
			return trimmed.substring(start, end + 1).trim();
		}
		return trimmed.trim();
	}

	private void normalizePlotStringFields(JsonNode node) {
		if (!(node instanceof ObjectNode obj)) {
			return;
		}
		if (obj.has("plot") && obj.get("plot") instanceof ObjectNode plotObj) {
			flattenObjectFieldsToText(plotObj);
		}
		else {
			flattenObjectFieldsToText(obj);
		}
	}

	private void flattenObjectFieldsToText(ObjectNode obj) {
		for (Map.Entry<String, JsonNode> entry : obj.properties()) {
			JsonNode val = entry.getValue();
			if (val != null && (val.isArray() || val.isObject())) {
				obj.put(entry.getKey(), jsonNodeToReadableText(val));
			}
		}
	}

	private String jsonNodeToReadableText(JsonNode node) {
		if (node == null || node.isNull()) {
			return "";
		}
		if (node.isString() || node.isNumber() || node.isBoolean()) {
			return node.asString();
		}
		if (node.isArray()) {
			StringBuilder sb = new StringBuilder();
			for (JsonNode item : node) {
				String text = jsonNodeToReadableText(item);
				if (!text.isBlank()) {
					if (!sb.isEmpty()) sb.append("\n");
					sb.append("- ").append(text.trim());
				}
			}
			return sb.toString();
		}
		if (node.isObject()) {
			StringBuilder sb = new StringBuilder();
			for (Map.Entry<String, JsonNode> field : node.properties()) {
				String text = jsonNodeToReadableText(field.getValue());
				if (!text.isBlank()) {
					if (!sb.isEmpty()) sb.append(" | ");
					sb.append(field.getKey()).append(": ").append(text.trim());
				}
			}
			return sb.toString();
		}
		return node.toString();
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private String safe(String value) {
		return value != null ? value : "";
	}
}
