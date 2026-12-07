package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.StringJoiner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.viveksadhu9725.helpdesk.RepositoryTest;

/** Migration V9: ai.kb_documents, ai.kb_chunks, 768-dim pgvector index and keyword search index. */
@RepositoryTest
class KnowledgeBaseSchemaTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void migrationV9IsRecordedSuccessfully() {
		Boolean v9Success = jdbc.queryForObject(
				"SELECT success FROM flyway_schema_history WHERE version = '9'", Boolean.class);
		Boolean v10Success = jdbc.queryForObject(
				"SELECT success FROM flyway_schema_history WHERE version = '10'", Boolean.class);

		assertThat(v9Success).isTrue();
		assertThat(v10Success).isTrue();
	}

	@Test
	void embeddingMetadataColumnsAndConstraintExistFromV10() {
		List<String> columns = jdbc.queryForList("""
				SELECT column_name
				FROM information_schema.columns
				WHERE table_schema = 'ai' AND table_name = 'kb_documents'
				""", String.class);

		assertThat(columns).contains("embedding_provider", "embedding_model", "embedding_dim");

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> jdbc.update("""
				INSERT INTO ai.kb_documents
				(title, source_type, embedding_provider, embedding_model, embedding_dim, created_at, updated_at)
				VALUES ('Bad Dim Metadata', 'ARTICLE', 'gemini', 'gemini-embedding-2', 0, now(), now())
				"""));
	}

	@Test
	void knowledgeBaseTablesAndVectorColumnExistWith768Dimensions() {
		List<String> tables = jdbc.queryForList(
				"SELECT table_name FROM information_schema.tables WHERE table_schema = 'ai' ORDER BY table_name",
				String.class);

		assertThat(tables).contains("kb_chunks", "kb_documents");

		String embeddingType = jdbc.queryForObject("""
				SELECT format_type(a.atttypid, a.atttypmod)
				FROM pg_attribute a
				JOIN pg_class c ON c.oid = a.attrelid
				JOIN pg_namespace n ON n.oid = c.relnamespace
				WHERE n.nspname = 'ai' AND c.relname = 'kb_chunks' AND a.attname = 'embedding'
				""", String.class);

		String searchVectorType = jdbc.queryForObject("""
				SELECT format_type(a.atttypid, a.atttypmod)
				FROM pg_attribute a
				JOIN pg_class c ON c.oid = a.attrelid
				JOIN pg_namespace n ON n.oid = c.relnamespace
				WHERE n.nspname = 'ai' AND c.relname = 'kb_chunks' AND a.attname = 'search_vector'
				""", String.class);

		assertThat(embeddingType).isEqualTo("vector(768)");
		assertThat(searchVectorType).isEqualTo("tsvector");
	}

	@Test
	void hnswCosineAndKeywordGinIndexesExist() {
		String vectorIndexAm = jdbc.queryForObject("""
				SELECT am.amname
				FROM pg_class idx
				JOIN pg_namespace n ON n.oid = idx.relnamespace
				JOIN pg_am am ON am.oid = idx.relam
				WHERE n.nspname = 'ai' AND idx.relname = 'kb_chunks_embedding_hnsw_idx'
				""", String.class);

		String vectorIndexDef = jdbc.queryForObject("""
				SELECT indexdef
				FROM pg_indexes
				WHERE schemaname = 'ai' AND tablename = 'kb_chunks' AND indexname = 'kb_chunks_embedding_hnsw_idx'
				""", String.class);

		String keywordIndexAm = jdbc.queryForObject("""
				SELECT am.amname
				FROM pg_class idx
				JOIN pg_namespace n ON n.oid = idx.relnamespace
				JOIN pg_am am ON am.oid = idx.relam
				WHERE n.nspname = 'ai' AND idx.relname = 'kb_chunks_search_vector_idx'
				""", String.class);

		assertThat(vectorIndexAm).isEqualTo("hnsw");
		assertThat(vectorIndexDef).contains("vector_cosine_ops");
		assertThat(keywordIndexAm).isEqualTo("gin");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", " Leading", "Trailing " })
	void blankOrUntrimmedDocumentTitlesAreRefused(String title) {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertDocument(title, "MD", "guide.md", "text/markdown", null, 0));
	}

	@Test
	void unknownSourceTypeIsRefused() {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertDocument("Valid Title", "DOCX", "guide.docx", null, null, 0));
	}

	@Test
	void negativeChunkCountIsRefused() {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertDocument("Valid Title", "TXT", "notes.txt", "text/plain", null, -1));
	}

	@Test
	void invalidChecksumFormatIsRefused() {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertDocument("Valid Title", "TXT", "notes.txt", "text/plain", "NOT-HEX", 0));
	}

	@Test
	void documentCategoryForeignKeyMustExist() {
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> jdbc.update("""
				INSERT INTO ai.kb_documents
				(title, source_type, category_id, created_at, updated_at)
				VALUES ('Bad Category', 'ARTICLE', -1, now(), now())
				"""));
	}

	@Test
	void documentCreatedByForeignKeyMustExist() {
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> jdbc.update("""
				INSERT INTO ai.kb_documents
				(title, source_type, created_by, created_at, updated_at)
				VALUES ('Bad Author', 'ARTICLE', -1, now(), now())
				"""));
	}

	@Test
	void duplicateChunkIndexForSameDocumentIsRefused() {
		long docId = insertDocument("Refund Policy", "MD", "refunds.md", "text/markdown", "a".repeat(64), 1);
		insertChunk(docId, 0, "Eligibility", "Refund requests must be submitted within 14 days.", basisVector(0));

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(
				() -> insertChunk(docId, 0, "Duplicate", "Duplicate chunk index should fail.", basisVector(1)));
	}

	@Test
	void negativeChunkIndexIsRefused() {
		long docId = insertDocument("Refund Policy", "MD", "refunds.md", "text/markdown", "a".repeat(64), 1);

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertChunk(docId, -1, "Negative", "Negative index should fail.", basisVector(1)));
	}

	@Test
	void untrimmedSectionTitleIsRefused() {
		long docId = insertDocument("Refund Policy", "MD", "refunds.md", "text/markdown", "a".repeat(64), 1);

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertChunk(docId, 0, "Untrimmed ", "Content text.", basisVector(1)));
	}

	@Test
	void blankChunkContentIsRefused() {
		long docId = insertDocument("Refund Policy", "MD", "refunds.md", "text/markdown", "a".repeat(64), 1);

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertChunk(docId, 0, "Blank content", "   ", basisVector(1)));
	}

	@Test
	void chunkWithoutValidDocumentForeignKeyIsRefused() {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertChunk(-999L, 0, "Missing doc", "Orphan chunk should fail.", basisVector(1)));
	}

	@Test
	void wrongEmbeddingDimensionIsRefused() {
		long docId = insertDocument("Refund Policy", "MD", "refunds.md", "text/markdown", "a".repeat(64), 1);

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> insertChunk(docId, 0, "Wrong Dim", "Three dimensions instead of 768.", "[1,2,3]"));
	}

	@Test
	void supportsVectorCosineSearchKeywordSearchAndCascadeDelete() {
		long docId = insertDocument("Campus Wi-Fi Guide", "PDF", "wifi.pdf", "application/pdf", "b".repeat(64), 2);
		String billingText = "Fee refund requests require your payment receipt and bank reference number.";
		String wifiText = "Connect to eduroam Wi-Fi using your institutional email and portal password.";

		insertChunk(docId, 0, "Page 1 - Fee Refunds", billingText, basisVector(0));
		insertChunk(docId, 1, "Page 2 - Campus Wi-Fi", wifiText, basisVector(1));

		String nearestSection = jdbc.queryForObject("""
				SELECT section_title
				FROM ai.kb_chunks
				WHERE document_id = ?
				ORDER BY embedding <=> CAST(? AS vector)
				LIMIT 1
				""", String.class, docId, basisVector(1));

		assertThat(nearestSection).isEqualTo("Page 2 - Campus Wi-Fi");

		List<String> keywordMatches = jdbc.queryForList("""
				SELECT section_title
				FROM ai.kb_chunks
				WHERE document_id = ?
				  AND search_vector @@ websearch_to_tsquery('english', 'eduroam password')
				""", String.class, docId);

		assertThat(keywordMatches).containsExactly("Page 2 - Campus Wi-Fi");

		jdbc.update("DELETE FROM ai.kb_documents WHERE id = ?", docId);
		Integer remainingChunks = jdbc.queryForObject(
				"SELECT count(*) FROM ai.kb_chunks WHERE document_id = ?", Integer.class, docId);
		assertThat(remainingChunks).isZero();
	}

	private long insertDocument(String title, String sourceType, String fileName, String contentType, String checksum,
			int chunkCount) {
		return jdbc.queryForObject("""
				INSERT INTO ai.kb_documents
				(title, source_type, file_name, content_type, checksum_sha256, chunk_count, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, now(), now())
				RETURNING id
				""", Long.class, title, sourceType, fileName, contentType, checksum, chunkCount);
	}

	private void insertChunk(long documentId, int chunkIndex, String sectionTitle, String content, String vector) {
		jdbc.update("""
				INSERT INTO ai.kb_chunks
				(document_id, chunk_index, section_title, content, char_count, embedding, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, CAST(? AS vector), now(), now())
				""", documentId, chunkIndex, sectionTitle, content, content.length(), vector);
	}

	private static String basisVector(int activeIndex) {
		StringJoiner joiner = new StringJoiner(",", "[", "]");
		for (int i = 0; i < 768; i++) {
			joiner.add(i == activeIndex ? "1" : "0");
		}
		return joiner.toString();
	}

}
