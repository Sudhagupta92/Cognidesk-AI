package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;

/** Bundle of retrieved DB chunks and their deduplicated verified {@link Citation} DTOs. */
public record RetrievalResult(List<RetrievedChunk> chunks, List<Citation> citations) {

	public RetrievalResult {
		chunks = chunks == null ? List.of() : List.copyOf(chunks);
		citations = citations == null ? List.of() : List.copyOf(citations);
	}

}
