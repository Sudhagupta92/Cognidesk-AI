package io.github.viveksadhu9725.helpdesk.rag;

/** Lightweight chunk summary returned on admin document inspection (without embedding vectors). */
public record KbChunkPreview(
		long id,
		int chunkIndex,
		String sectionTitle,
		int charCount,
		String content) {
}
