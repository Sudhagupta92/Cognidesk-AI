package io.github.viveksadhu9725.helpdesk.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

/**
 * Wires the active {@link EmbeddingProvider} and {@link GroundedAnswerGenerator} from
 * {@link RagProperties} and {@link GeminiProperties}, keeping provider selection in one place and
 * preserving deterministic {@code fake} mode as a safe fallback.
 */
@Configuration(proxyBeanMethods = false)
public class RagConfig {

	private static final Logger log = LoggerFactory.getLogger(RagConfig.class);

	@Bean
	public GeminiClientAdapter geminiClientAdapter(GeminiProperties geminiProperties) {
		return new SdkGeminiClientAdapter(geminiProperties);
	}

	/** Convenience overload for unit tests verifying provider wiring without Spring Boot. */
	public EmbeddingProvider embeddingProvider(RagProperties properties) {
		GeminiProperties defaults = GeminiProperties.withDefaults();
		return embeddingProvider(properties, new SdkGeminiClientAdapter(defaults), defaults);
	}

	@Bean
	public EmbeddingProvider embeddingProvider(
			RagProperties properties,
			GeminiClientAdapter geminiClient,
			GeminiProperties geminiProperties) {
		if (properties.providerType() == RagProviderType.GEMINI && !geminiProperties.hasApiKey()) {
			log.warn("LLM_PROVIDER=gemini is active without GEMINI_API_KEY; Gemini AI calls will return 503 AI_UNAVAILABLE until configured.");
		}
		return switch (properties.providerType()) {
			case FAKE -> new DeterministicFakeEmbeddingProvider(properties.embeddingDim());
			case GEMINI -> new GeminiEmbeddingProvider(geminiClient, geminiProperties, properties.embeddingDim());
			case OLLAMA ->
				new UnconfiguredSemanticEmbeddingProvider(properties.providerType(), properties.embeddingDim());
		};
	}

	@Bean
	public GroundedAnswerGenerator groundedAnswerGenerator(
			RagProperties properties,
			GeminiClientAdapter geminiClient,
			GeminiProperties geminiProperties,
			JsonMapper jsonMapper) {
		return switch (properties.providerType()) {
			case FAKE, OLLAMA -> new LocalExtractiveAnswerGenerator(properties);
			case GEMINI -> new GeminiGroundedAnswerGenerator(geminiClient, geminiProperties, jsonMapper);
		};
	}

}
