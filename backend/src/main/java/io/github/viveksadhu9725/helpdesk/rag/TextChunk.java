package io.github.viveksadhu9725.helpdesk.rag;

/**
 * One cleaned, non-empty chunk extracted from a knowledge base document before embedding.
 *
 * @param chunkIndex zero-based sequential position within the document
 * @param sectionTitle section heading or page label ({@code ""} when absent; trimmed, <= 200 chars)
 * @param content trimmed non-blank chunk text
 * @param charCount character length of {@code content}
 */
public record TextChunk(int chunkIndex, String sectionTitle, String content, int charCount) {

	public TextChunk {
		if (chunkIndex < 0) {
			throw new IllegalArgumentException("chunkIndex must not be negative.");
		}
		sectionTitle = sectionTitle == null ? "" : sectionTitle.strip();
		if (sectionTitle.length() > 200) {
			sectionTitle = sectionTitle.substring(0, 200).strip();
		}
		if (content == null || content.isBlank()) {
			throw new IllegalArgumentException("Chunk content must not be blank.");
		}
		content = content.strip();
		charCount = content.length();
	}

}
