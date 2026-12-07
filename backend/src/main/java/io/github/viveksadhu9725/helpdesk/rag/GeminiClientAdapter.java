package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;

import com.google.genai.types.Schema;

/**
 * Narrow wrapper around the Gemini SDK so production code uses the official {@code com.google.genai}
 * client while tests can inject mock responses without making network or paid API calls.
 */
public interface GeminiClientAdapter {

	String generateStructuredJson(
			String model,
			String systemInstruction,
			String userPrompt,
			Schema responseSchema,
			double temperature,
			int maxOutputTokens);

	List<float[]> embedTexts(
			String model,
			List<String> texts,
			EmbeddingProvider.TaskType taskType,
			int outputDimensions);

}
