package io.github.viveksadhu9725.helpdesk.rag;

import java.util.Locale;

/**
 * Supported RAG embedding / LLM provider modes, mapped from {@code LLM_PROVIDER}.
 *
 * <p>{@link #FAKE} provides deterministic local testing/development behavior without external API
 * keys; {@link #GEMINI} and {@link #OLLAMA} reserve extension seams for real semantic models.
 */
public enum RagProviderType {

	FAKE, GEMINI, OLLAMA;

	public static RagProviderType fromConfig(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("LLM_PROVIDER must not be blank (allowed: fake, gemini, ollama).");
		}
		String normalized = raw.strip().toUpperCase(Locale.ROOT);
		try {
			return RagProviderType.valueOf(normalized);
		}
		catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException(
					"Unsupported LLM_PROVIDER value '" + raw.strip() + "' (allowed: fake, gemini, ollama).");
		}
	}

}
