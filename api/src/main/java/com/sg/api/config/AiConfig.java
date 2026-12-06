package com.sg.api.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

@Configuration
public class AiConfig {

	private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

	@Bean
	public TokenCountEstimator tokenCountEstimator() {
		return new JTokkitTokenCountEstimator();
	}

	@Bean
	public TokenTextSplitter ragTextSplitter(
			@Value("${app.rag.chunk-size-tokens:350}") int chunkSizeTokens) {
		return TokenTextSplitter.builder()
				.withChunkSize(chunkSizeTokens)
				.withMinChunkSizeChars(80)
				.withMinChunkLengthToEmbed(5)
				.withKeepSeparator(true)
				.build();
	}

	@Bean
	public SimpleVectorStore vectorStore(
			EmbeddingModel embeddingModel,
			@Value("${app.rag.store-path:./data/vector-store.json}") String storePath) {
		SimpleVectorStore vectorStore = SimpleVectorStore.builder(embeddingModel).build();
		File storeFile = new File(storePath);
		if (storeFile.exists() && storeFile.isFile() && storeFile.length() > 0) {
			try {
				vectorStore.load(storeFile);
				log.info("Loaded persisted RAG vector store from {}", storeFile.getAbsolutePath());
			}
			catch (Exception ex) {
				log.warn("Could not load RAG vector store from {}: {}", storeFile.getAbsolutePath(), ex.getMessage());
			}
		}
		return vectorStore;
	}

	@Bean
	public ChatClient storyChatClient(ChatClient.Builder chatClientBuilder) {
		return chatClientBuilder
				.defaultSystem("""
						You are an expert fiction author, narrative architect, and continuity editor.
						Follow the provided story premise, plot details, retrieved character/lore/scene context, and recent prose strictly.
						Write vivid, consistent prose directly without meta-commentary or preambles.
						""")
				.build();
	}
}
