package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class CitationMapperTest {

	@Test
	void mapsRetrievedChunksToBoundedDeduplicatedCitations() {
		var mapper = new CitationMapper(45);
		var chunk1 = new RetrievedChunk(101L, 10L, "Wi-Fi Guide", KbSourceType.MD, 0, "Setup",
				"Connect to the campus wireless network using your portal username and password.", 0.91, 0.25, 0.032);
		var duplicateChunk1 = new RetrievedChunk(101L, 10L, "Wi-Fi Guide", KbSourceType.MD, 0, "Setup",
				"Duplicate instance should be skipped.", 0.91, 0.25, 0.032);
		var chunk2 = new RetrievedChunk(102L, 11L, "Account Help", KbSourceType.ARTICLE, 2, "",
				"Reset credentials online.", 0.74, 0.0, 0.015);

		List<Citation> citations = mapper.toCitations(List.of(chunk1, duplicateChunk1, chunk2));

		assertThat(citations).hasSize(2);
		Citation c1 = citations.get(0);
		assertThat(c1.documentId()).isEqualTo(10L);
		assertThat(c1.documentTitle()).isEqualTo("Wi-Fi Guide");
		assertThat(c1.sectionTitle()).isEqualTo("Setup");
		assertThat(c1.chunkIndex()).isEqualTo(0);
		assertThat(c1.excerpt()).endsWith("...");
		assertThat(c1.excerpt().length()).isLessThanOrEqualTo(45);
		assertThat(c1.similarityScore()).isEqualTo(0.91);

		Citation c2 = citations.get(1);
		assertThat(c2.documentId()).isEqualTo(11L);
		assertThat(c2.sectionTitle()).isEmpty();
		assertThat(c2.excerpt()).isEqualTo("Reset credentials online.");
	}

	@Test
	void verifyCitedChunksRejectsUnretrievedChunkIds() {
		var mapper = new CitationMapper(200);
		var retrievedA = new RetrievedChunk(55L, 5L, "Fee Refunds", KbSourceType.PDF, 1, "Page 2",
				"Submit refund form R12 before Friday.", 0.88, 0.1, 0.03);
		var retrievedB = new RetrievedChunk(56L, 5L, "Fee Refunds", KbSourceType.PDF, 2, "Page 3",
				"Bank transfer completes in five days.", 0.72, 0.0, 0.015);

		// 999L and 55L duplicate must not create invented or repeated citations.
		List<Citation> verified = mapper.verifyCitedChunks(
				List.of(retrievedA, retrievedB),
				List.of(999L, 55L, 55L));

		assertThat(verified).hasSize(1);
		assertThat(verified.get(0).documentId()).isEqualTo(5L);
		assertThat(verified.get(0).sectionTitle()).isEqualTo("Page 2");
		assertThat(verified.get(0).chunkIndex()).isEqualTo(1);
	}

}
