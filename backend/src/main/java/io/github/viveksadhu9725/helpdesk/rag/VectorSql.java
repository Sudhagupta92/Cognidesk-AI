package io.github.viveksadhu9725.helpdesk.rag;

/** Formatting and validation helpers for {@code pgvector} parameters and scores. */
public final class VectorSql {

	private VectorSql() {
	}

	/**
	 * Converts an embedding vector into PostgreSQL {@code pgvector} literal format ({@code [v0,v1,...]}),
	 * checking length and rejecting non-finite numbers.
	 */
	public static String toPgVectorLiteral(float[] embedding, int expectedDimensions) {
		if (embedding == null) {
			throw new IllegalArgumentException("Embedding vector must not be null.");
		}
		if (embedding.length != expectedDimensions) {
			throw new IllegalArgumentException(
					"Expected embedding of dimension " + expectedDimensions + " but got " + embedding.length + ".");
		}
		StringBuilder sb = new StringBuilder(expectedDimensions * 10);
		sb.append('[');
		for (int i = 0; i < embedding.length; i++) {
			float value = embedding[i];
			if (!Float.isFinite(value)) {
				throw new IllegalArgumentException("Embedding vector contains non-finite value at index " + i + ".");
			}
			if (i > 0) {
				sb.append(',');
			}
			sb.append(value);
		}
		sb.append(']');
		return sb.toString();
	}

	/** Validates finiteness and dimension match, then returns a unit-length L2-normalized vector. */
	public static float[] l2Normalize(float[] values, int expectedDimensions) {
		if (values == null) {
			throw new IllegalArgumentException("Embedding vector must not be null.");
		}
		if (values.length != expectedDimensions) {
			throw new IllegalArgumentException(
					"Expected embedding of dimension " + expectedDimensions + " but got " + values.length + ".");
		}
		double sumSquares = 0.0;
		for (int i = 0; i < values.length; i++) {
			float v = values[i];
			if (!Float.isFinite(v)) {
				throw new IllegalArgumentException("Embedding vector contains non-finite value at index " + i + ".");
			}
			sumSquares += (double) v * v;
		}
		if (sumSquares <= 0.0) {
			throw new IllegalStateException("Embedding norm cannot be zero.");
		}
		double norm = Math.sqrt(sumSquares);
		float[] result = new float[values.length];
		for (int i = 0; i < values.length; i++) {
			result[i] = (float) (values[i] / norm);
		}
		return result;
	}

	/** Validates finiteness and returns a unit-length L2-normalized {@code float[]} from double accumulators. */
	public static float[] l2Normalize(double[] values) {
		if (values == null || values.length == 0) {
			throw new IllegalArgumentException("Embedding vector must not be empty.");
		}
		double sumSquares = 0.0;
		for (double v : values) {
			if (!Double.isFinite(v)) {
				throw new IllegalArgumentException("Embedding vector contains non-finite value.");
			}
			sumSquares += v * v;
		}
		if (sumSquares <= 0.0) {
			throw new IllegalStateException("Embedding norm cannot be zero for non-blank input.");
		}
		double norm = Math.sqrt(sumSquares);
		float[] result = new float[values.length];
		for (int i = 0; i < values.length; i++) {
			result[i] = (float) (values[i] / norm);
		}
		return result;
	}

	/** Clamps floating-point cosine similarity noise cleanly to {@code [-1.0, 1.0]}. */
	public static double clampCosineSimilarity(double score) {
		if (Double.isNaN(score)) {
			return 0.0;
		}
		return Math.max(-1.0, Math.min(1.0, score));
	}

}
