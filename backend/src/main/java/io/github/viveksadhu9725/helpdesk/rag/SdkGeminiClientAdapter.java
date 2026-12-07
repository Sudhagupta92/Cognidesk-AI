package io.github.viveksadhu9725.helpdesk.rag;

import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.Content;
import com.google.genai.types.ContentEmbedding;
import com.google.genai.types.EmbedContentConfig;
import com.google.genai.types.EmbedContentResponse;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.Part;
import com.google.genai.types.Schema;

/**
 * Official Google GenAI Java SDK ({@code com.google.genai.Client}) implementation with lazy client
 * creation, explicit request timeouts, safe error translation, and batch embedding support.
 */
public class SdkGeminiClientAdapter implements GeminiClientAdapter, AutoCloseable {

	static final int MAX_EMBED_BATCH_SIZE = 50;

	private static final Logger log = LoggerFactory.getLogger(SdkGeminiClientAdapter.class);

	private final GeminiProperties properties;

	private final Object clientLock = new Object();

	private volatile Client client;

	public SdkGeminiClientAdapter(GeminiProperties properties) {
		this.properties = Objects.requireNonNull(properties, "GeminiProperties must not be null.");
	}

	SdkGeminiClientAdapter(GeminiProperties properties, Client client) {
		this.properties = Objects.requireNonNull(properties, "GeminiProperties must not be null.");
		this.client = Objects.requireNonNull(client, "Client must not be null.");
	}

	@Override
	public String generateStructuredJson(
			String model,
			String systemInstruction,
			String userPrompt,
			Schema responseSchema,
			double temperature,
			int maxOutputTokens) {
		Client activeClient = requireClient();
		GenerateContentConfig config = GenerateContentConfig.builder()
			.httpOptions(timeoutOptions())
			.systemInstruction(Content.fromParts(Part.fromText(systemInstruction)))
			.temperature((float) temperature)
			.maxOutputTokens(maxOutputTokens)
			.responseMimeType("application/json")
			.responseSchema(responseSchema)
			.build();

		try {
			GenerateContentResponse response = activeClient.models.generateContent(model, userPrompt, config);
			String text = response == null ? null : response.text();
			if (text == null || text.isBlank()) {
				throw new AiUnavailableException("The Gemini AI service returned an empty answer response.");
			}
			return text;
		}
		catch (AiUnavailableException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw translateException("answer generation", ex);
		}
	}

	@Override
	public List<float[]> embedTexts(
			String model,
			List<String> texts,
			EmbeddingProvider.TaskType taskType,
			int outputDimensions) {
		if (texts == null || texts.isEmpty()) {
			return List.of();
		}
		Client activeClient = requireClient();

		List<String> preparedInputs = prepareEmbeddingInputs(model, texts, taskType);
		EmbedContentConfig config = buildEmbedConfig(model, taskType, outputDimensions);

		List<float[]> vectors = new ArrayList<>(preparedInputs.size());
		for (int start = 0; start < preparedInputs.size(); start += MAX_EMBED_BATCH_SIZE) {
			int end = Math.min(preparedInputs.size(), start + MAX_EMBED_BATCH_SIZE);
			List<String> batch = preparedInputs.subList(start, end);
			try {
				EmbedContentResponse response = activeClient.models.embedContent(model, batch, config);
				List<ContentEmbedding> returned = response == null
						? List.of()
						: response.embeddings().orElse(List.of());
				if (returned.size() != batch.size()) {
					throw new AiUnavailableException("The Gemini embedding service returned an unexpected vector count.");
				}
				for (ContentEmbedding item : returned) {
					vectors.add(toFloatArray(item));
				}
			}
			catch (AiUnavailableException ex) {
				throw ex;
			}
			catch (RuntimeException ex) {
				throw translateException("embedding generation", ex);
			}
		}
		return List.copyOf(vectors);
	}

	@Override
	public void close() {
		Client current = this.client;
		if (current != null) {
			current.close();
		}
	}

	private Client requireClient() {
		Client current = this.client;
		if (current != null) {
			return current;
		}
		synchronized (clientLock) {
			if (this.client == null) {
				if (!properties.hasApiKey()) {
					throw new AiUnavailableException(
							"Gemini API key is not configured. Set GEMINI_API_KEY or switch LLM_PROVIDER=fake.");
				}
				this.client = Client.builder()
					.apiKey(properties.apiKey())
					.httpOptions(timeoutOptions())
					.build();
			}
			return this.client;
		}
	}

	private HttpOptions timeoutOptions() {
		return HttpOptions.builder().timeout(properties.timeoutMs()).build();
	}

	private EmbedContentConfig buildEmbedConfig(String model, EmbeddingProvider.TaskType taskType,
			int outputDimensions) {
		EmbedContentConfig.Builder builder = EmbedContentConfig.builder()
			.httpOptions(timeoutOptions())
			.outputDimensionality(outputDimensions);
		if (!usesInstructionPrefixModel(model)) {
			builder.taskType(taskType == EmbeddingProvider.TaskType.QUERY ? "RETRIEVAL_QUERY" : "RETRIEVAL_DOCUMENT");
		}
		return builder.build();
	}

	static List<String> prepareEmbeddingInputs(String model, List<String> texts, EmbeddingProvider.TaskType taskType) {
		if (!usesInstructionPrefixModel(model)) {
			return texts;
		}
		String prefix = taskType == EmbeddingProvider.TaskType.QUERY
				? "task: question answering | query: "
				: "title: none | text: ";
		return texts.stream().map(text -> prefix + text).toList();
	}

	static boolean usesInstructionPrefixModel(String model) {
		return model != null && model.strip().toLowerCase(Locale.ROOT).startsWith("gemini-embedding-2");
	}

	private static float[] toFloatArray(ContentEmbedding embedding) {
		if (embedding == null) {
			throw new AiUnavailableException("The Gemini embedding service returned a null vector.");
		}
		List<Float> values = embedding.values().orElse(List.of());
		if (values.isEmpty()) {
			throw new AiUnavailableException("The Gemini embedding service returned an empty vector.");
		}
		float[] result = new float[values.size()];
		for (int i = 0; i < values.size(); i++) {
			Float v = values.get(i);
			if (v == null || !Float.isFinite(v)) {
				throw new AiUnavailableException("The Gemini embedding service returned non-finite vector values.");
			}
			result[i] = v;
		}
		return result;
	}

	private static AiUnavailableException translateException(String operation, RuntimeException ex) {
		if (ex instanceof ApiException apiEx) {
			int code = apiEx.code();
			log.warn("Gemini API {} failed (status={}, code={})", operation, apiEx.status(), code);
			if (code == 429) {
				return new AiUnavailableException(
						"The Gemini AI service is temporarily rate-limited. Please wait a moment and try again.");
			}
			if (code == 401 || code == 403) {
				return new AiUnavailableException(
						"The configured Gemini API key was rejected or lacks permission for this model.");
			}
			if (code == 408 || code == 504) {
				return new AiUnavailableException(
						"The Gemini AI service timed out while processing the request. Please try again.");
			}
			if (code == 404) {
				return new AiUnavailableException(
						"The configured Gemini model was not found or is unsupported. Check GEMINI_CHAT_MODEL and GEMINI_EMBED_MODEL.");
			}
			return new AiUnavailableException("The Gemini AI service failed to complete the request.");
		}

		if (ex instanceof GenAiIOException || hasCause(ex, InterruptedIOException.class)
				|| hasCause(ex, TimeoutException.class)) {
			log.warn("Gemini {} network/timeout failure: {}", operation, ex.getClass().getSimpleName());
			return new AiUnavailableException(
					"Unable to reach the Gemini AI service within the configured timeout. Please try again later.");
		}

		log.warn("Unexpected failure during Gemini {}: {}", operation, ex.getClass().getSimpleName());
		return new AiUnavailableException("The Gemini AI service is temporarily unavailable.");
	}

	private static boolean hasCause(Throwable error, Class<? extends Throwable> targetType) {
		Throwable current = error;
		int depth = 0;
		while (current != null && depth++ < 10) {
			if (targetType.isInstance(current)) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

}
