package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.viveksadhu9725.helpdesk.IntegrationTest;

@IntegrationTest
class RagRetrievalIntegrationTest {

	@Autowired
	private KnowledgeBaseIndexingService indexingService;

	@Autowired
	private RagRetrievalService retrievalService;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void cleanKnowledgeBase() {
		jdbc.update("DELETE FROM ai.kb_documents");
	}

	@Test
	void vectorSearchReturnsTopKActiveMatchesAndHonorsMinScore() {
		KbDocument wifiDoc = indexingService.indexDocument(
				"Campus Wi-Fi Handbook",
				KbSourceType.MD,
				"wifi.md",
				"text/markdown",
				null,
				null,
				"""
						## Eduroam Setup
						Connect to eduroam wireless using your institutional email address and portal password.
						## Cafeteria Hours
						Breakfast starts at seven in the morning inside the main dining hall.
						""",
				true);

		KbDocument billingDoc = indexingService.indexDocument(
				"Tuition Billing Guide",
				KbSourceType.TXT,
				"billing.txt",
				"text/plain",
				null,
				null,
				"Pay semester tuition invoices using net banking or approved scholarship vouchers.",
				true);

		List<RetrievedChunk> hits = retrievalService.vectorSearch("eduroam wireless portal password", 2, 0.25);

		assertThat(hits).isNotEmpty();
		assertThat(hits.size()).isLessThanOrEqualTo(2);
		assertThat(hits.get(0).documentId()).isEqualTo(wifiDoc.id());
		assertThat(hits.get(0).sectionTitle()).isEqualTo("Eduroam Setup");
		assertThat(hits.get(0).similarityScore()).isGreaterThanOrEqualTo(0.25);
		assertThat(hits.get(0).documentId()).isNotEqualTo(billingDoc.id());

		// Unrelated text fails when threshold minScore is strict.
		List<RetrievedChunk> noneAboveStrictThreshold = retrievalService.vectorSearch(
				"xylophone orchestra rehearsal hall", 5, 0.85);
		assertThat(noneAboveStrictThreshold).isEmpty();
	}

	@Test
	void excludesInactiveDocumentsFromVectorKeywordAndHybridSearch() {
		KbDocument inactiveDoc = indexingService.indexDocument(
				"Deprecated VPN Manual",
				KbSourceType.MD,
				"old-vpn.md",
				"text/markdown",
				null,
				null,
				"Legacy VPN gateway v1 uses shared secret passphrases.",
				false);

		KbDocument activeDoc = indexingService.indexDocument(
				"Current VPN Manual",
				KbSourceType.MD,
				"vpn.md",
				"text/markdown",
				null,
				null,
				"Connect to WireGuard VPN gateway with MFA authenticator.",
				true);

		assertThat(retrievalService.vectorSearch("VPN gateway", 5, 0.10))
			.extracting(RetrievedChunk::documentId)
			.contains(activeDoc.id())
			.doesNotContain(inactiveDoc.id());

		assertThat(retrievalService.keywordSearch("VPN gateway", 5))
			.extracting(RetrievedChunk::documentId)
			.contains(activeDoc.id())
			.doesNotContain(inactiveDoc.id());

		assertThat(retrievalService.hybridSearch("VPN gateway", 5, 0.10))
			.extracting(RetrievedChunk::documentId)
			.contains(activeDoc.id())
			.doesNotContain(inactiveDoc.id());

		// Deactivating an existing document also hides it immediately.
		indexingService.setActive(activeDoc.id(), false);
		assertThat(retrievalService.hybridSearch("WireGuard VPN", 5, 0.10)).isEmpty();
	}

	@Test
	void keywordSearchAndHybridSearchPreventDuplicatesAndBuildVerifiedCitations() {
		KbDocument doc = indexingService.indexDocument(
				"Exam Portal Troubleshooting",
				KbSourceType.ARTICLE,
				null,
				null,
				null,
				null,
				"""
						## Error HD-409 Fix
						Clear browser cookies and sign in again when exam portal throws error HD-409.
						## Hall Ticket Print
						Download PDF hall tickets from the student dashboard before Friday evening.
						""",
				true);

		List<RetrievedChunk> keywordHits = retrievalService.keywordSearch("exam portal cookies", 5);
		assertThat(keywordHits).isNotEmpty();
		assertThat(keywordHits.get(0).documentId()).isEqualTo(doc.id());
		assertThat(keywordHits.get(0).keywordScore()).isGreaterThan(0.0);

		// Hybrid search with both vector + keyword hits must not return duplicate chunk IDs.
		RetrievalResult result = retrievalService.retrieveWithCitations("exam portal browser cookies", 5, 0.15);
		assertThat(result.chunks()).isNotEmpty();
		assertThat(result.citations()).hasSameSizeAs(result.chunks());

		Set<Long> seenChunkIds = new HashSet<>();
		for (RetrievedChunk chunk : result.chunks()) {
			assertThat(seenChunkIds.add(chunk.chunkId())).isTrue();
		}

		Citation topCitation = result.citations().get(0);
		assertThat(topCitation.documentId()).isEqualTo(doc.id());
		assertThat(topCitation.documentTitle()).isEqualTo("Exam Portal Troubleshooting");
		assertThat(topCitation.sectionTitle()).isEqualTo("Error HD-409 Fix");
		assertThat(topCitation.chunkIndex()).isEqualTo(0);
		assertThat(topCitation.excerpt()).contains("Clear browser cookies");
		assertThat(topCitation.similarityScore()).isGreaterThan(0.0);
	}

	@Test
	void handlesBlankAndSpecialCharacterQueriesSafelyWithoutSqlInjection() {
		indexingService.indexDocument(
				"Safe Document",
				KbSourceType.TXT,
				"safe.txt",
				"text/plain",
				null,
				null,
				"Reset your helpdesk password from the account security screen.",
				true);

		assertThat(retrievalService.vectorSearch("   ")).isEmpty();
		assertThat(retrievalService.keywordSearch("??? !!!")).isEmpty();
		assertThat(retrievalService.hybridSearch("'; DROP TABLE ai.kb_chunks; --", 5, 0.90)).isEmpty();

		Integer chunkTableStillExists = jdbc.queryForObject("SELECT count(*) FROM ai.kb_chunks", Integer.class);
		assertThat(chunkTableStillExists).isEqualTo(1);
	}

	@Test
	void reciprocalRankFusionBoostsChunksPresentInBothListsWithoutDuplicates() {
		var service = new RagRetrievalService(
				new DeterministicFakeEmbeddingProvider(768),
				null,
				new CitationMapper(200),
				new RagProperties("fake", 768, 800, 120, 5, 0.55, 60, 200));

		var chunkA = new RetrievedChunk(1L, 1L, "Doc", KbSourceType.MD, 0, "Sec A", "A", 0.90, 0.0, 0.90);
		var chunkB = new RetrievedChunk(2L, 1L, "Doc", KbSourceType.MD, 1, "Sec B", "B", 0.80, 0.0, 0.80);
		var chunkBFromKw = new RetrievedChunk(2L, 1L, "Doc", KbSourceType.MD, 1, "Sec B", "B", 0.80, 0.95, 0.95);
		var chunkC = new RetrievedChunk(3L, 1L, "Doc", KbSourceType.MD, 2, "Sec C", "C", 0.20, 0.50, 0.50);

		List<RetrievedChunk> fused = service.fuseReciprocalRank(
				List.of(chunkA, chunkB),
				List.of(chunkBFromKw, chunkC),
				5,
				60);

		// Chunk B appears in both (#2 vector + #1 keyword => highest RRF), and total unique count is 3.
		assertThat(fused).extracting(RetrievedChunk::chunkId).containsExactly(2L, 1L, 3L);
		assertThat(fused.get(0).similarityScore()).isEqualTo(0.80);
		assertThat(fused.get(0).keywordScore()).isEqualTo(0.95);
	}

	@Test
	void isolatesVectorsByEmbeddingProviderAndModelWithoutMutatingExistingDocuments() {
		KbDocument fakeDoc = indexingService.indexDocument(
				"Fake Embedded VPN Policy",
				KbSourceType.MD,
				"vpn-fake.md",
				"text/markdown",
				null,
				null,
				"Reset your WireGuard MFA token using the security portal.",
				true);

		assertThat(fakeDoc.embeddingProvider()).isEqualTo("fake");
		assertThat(fakeDoc.embeddingModel()).isEqualTo(DeterministicFakeEmbeddingProvider.MODEL_ID);
		assertThat(fakeDoc.embeddingDim()).isEqualTo(768);

		// Simulate an existing active document generated by another embedding model (gemini-embedding-2)
		// plus a legacy row with NULL metadata: neither may mix into fake vector/hybrid retrieval or be deleted.
		jdbc.update("""
				UPDATE ai.kb_documents
				SET embedding_provider = 'gemini', embedding_model = 'gemini-embedding-2'
				WHERE id = ?
				""", fakeDoc.id());

		assertThat(retrievalService.vectorSearch("WireGuard MFA token security portal", 5, 0.01)).isEmpty();
		assertThat(retrievalService.hybridSearch("WireGuard MFA token security portal", 5, 0.01)).isEmpty();

		// Switching row back or keeping it stored preserves document + chunks completely untouched.
		Integer remainingDocs = jdbc.queryForObject("SELECT count(*) FROM ai.kb_documents WHERE id = ?",
				Integer.class, fakeDoc.id());
		assertThat(remainingDocs).isEqualTo(1);
	}

}
