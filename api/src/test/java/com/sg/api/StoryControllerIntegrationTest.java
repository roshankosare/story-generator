package com.sg.api;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StoryControllerIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private ChatModel chatModel;

	@MockitoBean
	private EmbeddingModel embeddingModel;

	@Test
	void storyPlotRagAnd8kBudgetStreamingFlow() throws Exception {
		stubModelsForStreaming();

		// 1. Create story
		String createStoryBody = """
				{
				  "title": "The Starlight Cartographer",
				  "premise": "A navigator charts disappearing constellations.",
				  "genre": "Fantasy",
				  "tone": "Wonder and Mystery",
				  "writingStyle": "Third-person limited"
				}
				""";
		MvcResult storyResult = mockMvc.perform(post("/api/v1/stories")
						.contentType(MediaType.APPLICATION_JSON)
						.content(createStoryBody))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.title").value("The Starlight Cartographer"))
				.andReturn();

		JsonNode storyJson = objectMapper.readTree(storyResult.getResponse().getContentAsString());
		long storyId = storyJson.get("id").asLong();

		// 2. Upsert plot containing characters, worldDetails, and plotBeats (auto-chunked & indexed to RAG)
		String plotBody = """
				{
				  "summary": "Lyra sails beyond the Astral Reef to restore the fallen stars.",
				  "centralConflict": "Time vs. fading memory of the cosmos",
				  "incitingIncident": "The North Star vanishes from her astrolabe.",
				  "climax": "Reigniting the Celestial Beacon",
				  "themes": "Hope, memory, discovery",
				  "characters": "Lyra Vance (Protagonist): Resilient star-cartographer searching for her brother. Captain Orin (Mentor): Grizzled helmsman of the Dawn Treader.",
				  "worldDetails": "Astral Astrolabe: A brass instrument forged from meteorite glass that points toward dying stars. Astral Reef: A luminous nebula where gravity bends.",
				  "plotBeats": "1. Act I - The Vanishing Star: Lyra notices the constellation missing. 2. Act II - Entering the Astral Reef."
				}
				""";
		mockMvc.perform(put("/api/v1/stories/" + storyId + "/plot")
						.contentType(MediaType.APPLICATION_JSON)
						.content(plotBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.characters").value(org.hamcrest.Matchers.containsString("Lyra Vance")))
				.andExpect(jsonPath("$.worldDetails").value(org.hamcrest.Matchers.containsString("Astral Astrolabe")));

		// 3. RAG similarity search retrieves chunks based on what user wants to write next
		mockMvc.perform(get("/api/v1/stories/" + storyId + "/rag/search")
						.param("query", "meteorite glass astrolabe"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].metadata.storyId").value(String.valueOf(storyId)));

		// 4. Stream story continuation within 8K token budget and appendToStory=true
		String generateBody = """
				{
				  "prompt": "Write the scene where Lyra checks her Astral Astrolabe at midnight.",
				  "useRag": true,
				  "temperature": 0.7,
				  "maxTokens": 500,
				  "appendToStory": true
				}
				""";
		MvcResult asyncResult = mockMvc.perform(post("/api/v1/stories/" + storyId + "/generate/stream")
						.contentType(MediaType.APPLICATION_JSON)
						.accept(MediaType.TEXT_EVENT_STREAM)
						.content(generateBody))
				.andExpect(request().asyncStarted())
				.andReturn();

		MvcResult sseResult = mockMvc.perform(asyncDispatch(asyncResult))
				.andExpect(status().isOk())
				.andReturn();

		String sseBody = sseResult.getResponse().getContentAsString();
		assertThat(sseBody).contains("event:token");
		assertThat(sseBody).contains("Once upon ");
		assertThat(sseBody).contains("a starlit sea.");
		assertThat(sseBody).contains("event:done");
		assertThat(sseBody).contains("\"outputTokensBudget\":500");

		// 5. Verify generated prose was appended to Story.content and wordCount updated
		mockMvc.perform(get("/api/v1/stories/" + storyId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").value("Once upon a starlit sea."))
				.andExpect(jsonPath("$.wordCount").value(5));

		// 6. Reindex RAG and test GET EventSource stream
		mockMvc.perform(post("/api/v1/stories/" + storyId + "/rag/reindex"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storyId").value(storyId));

		MvcResult getAsync = mockMvc.perform(get("/api/v1/stories/" + storyId + "/generate/stream")
						.param("prompt", "Continue the voyage.")
						.param("useRag", "false")
						.accept(MediaType.TEXT_EVENT_STREAM))
				.andExpect(request().asyncStarted())
				.andReturn();

		MvcResult getSse = mockMvc.perform(asyncDispatch(getAsync))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(getSse.getResponse().getContentAsString()).contains("event:done");

		// 7. Delete story
		mockMvc.perform(delete("/api/v1/stories/" + storyId))
				.andExpect(status().isNoContent());
	}

	@Test
	void generatePlotFromBasicIdeaAndStream() throws Exception {
		stubModelsForStreaming();

		String structuredPlotJson = """
				{
				  "suggestedTitle": "The Clockwork Archivist",
				  "premise": "An archivist discovers memories stored inside brass gears.",
				  "genre": "Steampunk Mystery",
				  "tone": "Atmospheric",
				  "plot": {
				    "summary": "Julian uncovers a conspiracy erased from the city's memory vaults.",
				    "centralConflict": "Truth vs. engineered amnesia",
				    "incitingIncident": "A ticking gear whispers his sister's name.",
				    "risingAction": "He decodes three hidden vaults across the lower wards.",
				    "climax": "Confronting the Grand Horologist inside the Spire.",
				    "fallingAction": "The stolen memories return to the citizens.",
				    "resolution": "Julian rebuilds the archive as an open library.",
				    "themes": "Memory, justice",
				    "characters": "Julian Mercer (Protagonist): Memory archivist. Grand Horologist (Antagonist): Architect of the vaults.",
				    "worldDetails": "Brass Memory Gears: Encode human recollections acoustically. Lower Wards: Fog-bound clockwork slums.",
				    "plotBeats": "1. Act I - The Whispering Gear. 2. Act II - The Lower Vaults. 3. Act III - The Spire Confrontation."
				  }
				}
				""";

		when(chatModel.call(any(Prompt.class)))
				.thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(structuredPlotJson)))));

		String ideaBody = """
				{
				  "idea": "A clockmaker finds human memories encoded inside antique brass gears.",
				  "targetChapters": 3,
				  "saveStory": true
				}
				""";

		MvcResult plotResult = mockMvc.perform(post("/api/v1/plots/generate")
						.contentType(MediaType.APPLICATION_JSON)
						.content(ideaBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.storyId").isNumber())
				.andExpect(jsonPath("$.title").value("The Clockwork Archivist"))
				.andExpect(jsonPath("$.plot.characters").value(org.hamcrest.Matchers.containsString("Julian Mercer")))
				.andExpect(jsonPath("$.plot.plotBeats").value(org.hamcrest.Matchers.containsString("The Whispering Gear")))
				.andReturn();

		long createdStoryId = objectMapper.readTree(plotResult.getResponse().getContentAsString())
				.get("storyId").asLong();

		MvcResult streamAsync = mockMvc.perform(get("/api/v1/plots/generate/stream")
						.param("idea", "A clockmaker finds memories inside brass gears.")
						.accept(MediaType.TEXT_EVENT_STREAM))
				.andExpect(request().asyncStarted())
				.andReturn();

		MvcResult streamResult = mockMvc.perform(asyncDispatch(streamAsync))
				.andExpect(status().isOk())
				.andReturn();
		assertThat(streamResult.getResponse().getContentAsString()).contains("Once upon ");
		assertThat(streamResult.getResponse().getContentAsString()).contains("event:done");

		mockMvc.perform(delete("/api/v1/stories/" + createdStoryId))
				.andExpect(status().isNoContent());
	}

	private void stubModelsForStreaming() {
		when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
		when(embeddingModel.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f, 0.3f});
		when(embeddingModel.embed(any(Document.class))).thenReturn(new float[]{0.1f, 0.2f, 0.3f});
		when(embeddingModel.embed(anyList(), any(), any()))
				.thenAnswer(inv -> ((List<?>) inv.getArgument(0)).stream()
						.map(x -> new float[]{0.1f, 0.2f, 0.3f})
						.toList());
		when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(
				new ChatResponse(List.of(new Generation(new AssistantMessage("Once upon ")))),
				new ChatResponse(List.of(new Generation(new AssistantMessage("a starlit sea."))))
		));
	}
}
