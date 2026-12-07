package io.github.viveksadhu9725.helpdesk.rag;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic local embedding provider for testing and offline development ({@code LLM_PROVIDER=fake}).
 *
 * <p><strong>Important limitation:</strong> this provider uses deterministic SHA-256 feature
 * hashing over lexical tokens and n-grams. It is <em>not</em> a semantic embedding model and does
 * not understand synonyms, intent, or meaning; it exists solely so vector storage, cosine indexing,
 * and retrieval pipelines can be tested repeatably without an API key or local LLM runtime.
 */
public class DeterministicFakeEmbeddingProvider implements EmbeddingProvider {

	static final String MODEL_ID = "deterministic-hash-v1";

	private static final Pattern WORD_PATTERN = Pattern.compile("[\\p{L}\\p{N}]+");

	private final int dimensions;

	public DeterministicFakeEmbeddingProvider(int dimensions) {
		if (dimensions <= 0) {
			throw new IllegalArgumentException("Embedding dimension must be positive.");
		}
		this.dimensions = dimensions;
	}

	@Override
	public RagProviderType providerType() {
		return RagProviderType.FAKE;
	}

	@Override
	public String modelId() {
		return MODEL_ID;
	}

	@Override
	public int dimensions() {
		return dimensions;
	}

	@Override
	public boolean isSemantic() {
		return false;
	}

	@Override
	public float[] embed(String text, TaskType taskType) {
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException("Text to embed must not be blank.");
		}
		String normalized = text.strip().toLowerCase(Locale.ROOT);
		List<String> words = extractWords(normalized);

		double[] accumulator = new double[dimensions];
		if (words.isEmpty()) {
			normalized.codePoints().forEach(cp -> projectFeature(accumulator, "cp:" + cp, 1.0));
		}
		else {
			for (int i = 0; i < words.size(); i++) {
				String word = words.get(i);
				projectFeature(accumulator, "w:" + word, 1.0);
				if (i + 1 < words.size()) {
					projectFeature(accumulator, "bg:" + word + "_" + words.get(i + 1), 0.6);
				}
				if (word.length() >= 4) {
					for (int start = 0; start <= word.length() - 3; start++) {
						projectFeature(accumulator, "tg:" + word.substring(start, start + 3), 0.25);
					}
				}
			}
		}

		return VectorSql.l2Normalize(accumulator);
	}

	private static List<String> extractWords(String text) {
		List<String> tokens = new ArrayList<>();
		Matcher matcher = WORD_PATTERN.matcher(text);
		while (matcher.find()) {
			tokens.add(matcher.group());
		}
		return tokens;
	}

	private void projectFeature(double[] target, String feature, double weight) {
		byte[] digest = sha256(feature);
		ByteBuffer buf = ByteBuffer.wrap(digest);

		int idx1 = Math.floorMod(buf.getInt(), dimensions);
		double sign1 = (buf.get() & 1) == 0 ? 1.0 : -1.0;
		target[idx1] += sign1 * weight;

		int idx2 = Math.floorMod(buf.getInt(), dimensions);
		double sign2 = (buf.get() & 1) == 0 ? 1.0 : -1.0;
		target[idx2] += sign2 * (weight * 0.5);
	}

	private static byte[] sha256(String input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 unavailable in JVM", ex);
		}
	}

}
