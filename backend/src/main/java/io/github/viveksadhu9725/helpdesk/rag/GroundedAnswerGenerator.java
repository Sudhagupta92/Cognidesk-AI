package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;

/**
 * Generates an answer grounded strictly in chunks retrieved from the knowledge base and reports the
 * database {@code chunkId} values actually used so citations remain verifiable.
 */
public interface GroundedAnswerGenerator {

	RagProviderType providerType();

	boolean isGenerativeModel();

	GeneratedAnswer generate(String question, List<RetrievedChunk> retrievedChunks);

	record GeneratedAnswer(String answer, boolean answered, List<Long> citedChunkIds) {
	}

}
