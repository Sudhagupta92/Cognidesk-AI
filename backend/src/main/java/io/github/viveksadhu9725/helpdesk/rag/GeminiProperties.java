package io.github.viveksadhu9725.helpdesk.rag;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * Gemini API configuration bound from {@code helpdesk.rag.gemini.*}.
 *
 * <p>Never logs or exposes {@code apiKey} via {@link #toString()}.
 */
@ConfigurationProperties("helpdesk.rag.gemini")
public record GeminiProperties(
		String apiKey,
		String chatModel,
		String embedModel,
		int timeoutMs,
		double temperature,
		int maxOutputTokens) {

	public static final String DEFAULT_CHAT_MODEL = "gemini-3.5-flash-lite";

	public static final String DEFAULT_EMBED_MODEL = "gemini-embedding-2";

	public static final int DEFAULT_TIMEOUT_MS = 15_000;

	public static final double DEFAULT_TEMPERATURE = 0.1;

	public static final int DEFAULT_MAX_OUTPUT_TOKENS = 1024;

	public static GeminiProperties withDefaults() {
		return new GeminiProperties("", DEFAULT_CHAT_MODEL, DEFAULT_EMBED_MODEL, DEFAULT_TIMEOUT_MS,
				DEFAULT_TEMPERATURE, DEFAULT_MAX_OUTPUT_TOKENS);
	}

	public GeminiProperties(String apiKey, String chatModel, String embedModel) {
		this(apiKey, chatModel, embedModel, DEFAULT_TIMEOUT_MS, DEFAULT_TEMPERATURE, DEFAULT_MAX_OUTPUT_TOKENS);
	}

	@ConstructorBinding
	public GeminiProperties {
		apiKey = apiKey == null ? "" : apiKey.strip();
		chatModel = requireNonBlank(chatModel, "GEMINI_CHAT_MODEL");
		embedModel = requireNonBlank(embedModel, "GEMINI_EMBED_MODEL");
		if (timeoutMs < 100 || timeoutMs > 120_000) {
			throw new IllegalArgumentException("GEMINI_TIMEOUT_MS must be between 100 and 120000.");
		}
		if (Double.isNaN(temperature) || temperature < 0.0 || temperature > 2.0) {
			throw new IllegalArgumentException("helpdesk.rag.gemini.temperature must be between 0.0 and 2.0.");
		}
		if (maxOutputTokens < 64 || maxOutputTokens > 8192) {
			throw new IllegalArgumentException("helpdesk.rag.gemini.max-output-tokens must be between 64 and 8192.");
		}
	}

	public boolean hasApiKey() {
		return !apiKey.isBlank();
	}

	@Override
	public String toString() {
		return "GeminiProperties[apiKey=" + (hasApiKey() ? "[REDACTED]" : "[EMPTY]")
				+ ", chatModel=" + chatModel
				+ ", embedModel=" + embedModel
				+ ", timeoutMs=" + timeoutMs
				+ ", temperature=" + temperature
				+ ", maxOutputTokens=" + maxOutputTokens + "]";
	}

	private static String requireNonBlank(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank.");
		}
		return value.strip();
	}

}
