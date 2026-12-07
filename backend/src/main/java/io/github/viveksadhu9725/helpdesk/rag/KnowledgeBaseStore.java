package io.github.viveksadhu9725.helpdesk.rag;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Parameterized JDBC persistence and search over {@code ai.kb_documents} and {@code ai.kb_chunks}.
 *
 * <p>All queries use bind parameters to prevent SQL injection and restrict retrieval strictly to
 * active knowledge base documents ({@code d.active = true}).
 */
@Repository
public class KnowledgeBaseStore {

	private static final String DOCUMENT_COLUMNS = """
			id, title, source_type, file_name, content_type, category_id, checksum_sha256,
			active, chunk_count, created_by, created_at, updated_at,
			embedding_provider, embedding_model, embedding_dim""";

	private static final Map<String, String> SORT_COLUMN_MAP = Map.of(
			"id", "id",
			"title", "title",
			"sourceType", "source_type",
			"active", "active",
			"chunkCount", "chunk_count",
			"createdAt", "created_at",
			"updatedAt", "updated_at");

	private final JdbcTemplate jdbc;

	public KnowledgeBaseStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public KbDocument insertDocument(
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			Long categoryId,
			String checksumSha256,
			boolean active,
			int chunkCount,
			Long createdBy,
			Instant now) {
		return insertDocument(title, sourceType, fileName, contentType, categoryId, checksumSha256, active, chunkCount,
				createdBy, null, null, null, now);
	}

	public KbDocument insertDocument(
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			Long categoryId,
			String checksumSha256,
			boolean active,
			int chunkCount,
			Long createdBy,
			String embeddingProvider,
			String embeddingModel,
			Integer embeddingDim,
			Instant now) {
		String sql = """
				INSERT INTO ai.kb_documents
				(title, source_type, file_name, content_type, category_id, checksum_sha256, active, chunk_count,
				 created_by, embedding_provider, embedding_model, embedding_dim, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				RETURNING\n""" + DOCUMENT_COLUMNS;
		Timestamp ts = Timestamp.from(now);
		return jdbc.queryForObject(sql, (rs, rowNum) -> mapDocument(rs),
				title,
				sourceType.name(),
				fileName,
				contentType,
				categoryId,
				checksumSha256,
				active,
				chunkCount,
				createdBy,
				embeddingProvider,
				embeddingModel,
				embeddingDim,
				ts,
				ts);
	}

	public void insertChunks(long documentId, List<TextChunk> chunks, List<float[]> embeddings, int expectedDimensions,
			Instant now) {
		if (chunks.size() != embeddings.size()) {
			throw new IllegalArgumentException("Chunks count must match embeddings count.");
		}
		if (chunks.isEmpty()) {
			return;
		}
		List<String> vectorLiterals = embeddings.stream()
			.map(vector -> VectorSql.toPgVectorLiteral(vector, expectedDimensions))
			.toList();

		String sql = """
				INSERT INTO ai.kb_chunks
				(document_id, chunk_index, section_title, content, char_count, embedding, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, CAST(? AS vector), ?, ?)
				""";
		Timestamp ts = Timestamp.from(now);

		jdbc.batchUpdate(sql, new BatchPreparedStatementSetter() {
			@Override
			public void setValues(PreparedStatement ps, int i) throws SQLException {
				TextChunk chunk = chunks.get(i);
				ps.setLong(1, documentId);
				ps.setInt(2, chunk.chunkIndex());
				ps.setString(3, chunk.sectionTitle());
				ps.setString(4, chunk.content());
				ps.setInt(5, chunk.charCount());
				ps.setString(6, vectorLiterals.get(i));
				ps.setTimestamp(7, ts);
				ps.setTimestamp(8, ts);
			}

			@Override
			public int getBatchSize() {
				return chunks.size();
			}
		});
	}

	public boolean existsByChecksumSha256(String checksumSha256) {
		if (checksumSha256 == null || checksumSha256.isBlank()) {
			return false;
		}
		Integer count = jdbc.queryForObject(
				"SELECT count(*) FROM ai.kb_documents WHERE checksum_sha256 = ?", Integer.class, checksumSha256);
		return count != null && count > 0;
	}

	public Optional<KbDocument> findDocumentById(long documentId) {
		String sql = "SELECT " + DOCUMENT_COLUMNS + " FROM ai.kb_documents WHERE id = ?";
		List<KbDocument> rows = jdbc.query(sql, (rs, rowNum) -> mapDocument(rs), documentId);
		return rows.stream().findFirst();
	}

	public List<KbDocument> listDocuments(boolean includeInactive) {
		String sql = includeInactive
				? "SELECT " + DOCUMENT_COLUMNS + " FROM ai.kb_documents ORDER BY created_at DESC, id DESC"
				: "SELECT " + DOCUMENT_COLUMNS
						+ " FROM ai.kb_documents WHERE active = true ORDER BY created_at DESC, id DESC";
		return jdbc.query(sql, (rs, rowNum) -> mapDocument(rs));
	}

	/**
	 * Paged, filtered document query using strict allow-listed column names for sorting and
	 * parameterized filters.
	 */
	public Page<KbDocument> findDocumentsPage(Boolean active, Long categoryId, KbSourceType sourceType, String search,
			Pageable pageable) {
		StringBuilder where = new StringBuilder(" WHERE 1=1");
		List<Object> params = new ArrayList<>();

		if (active != null) {
			where.append(" AND active = ?");
			params.add(active);
		}
		if (categoryId != null) {
			where.append(" AND category_id = ?");
			params.add(categoryId);
		}
		if (sourceType != null) {
			where.append(" AND source_type = ?");
			params.add(sourceType.name());
		}
		if (search != null && !search.isBlank()) {
			String escaped = escapeLike(search.strip());
			String pattern = "%" + escaped + "%";
			where.append(" AND (title ILIKE ? ESCAPE '\\' OR coalesce(file_name, '') ILIKE ? ESCAPE '\\')");
			params.add(pattern);
			params.add(pattern);
		}

		String countSql = "SELECT count(*) FROM ai.kb_documents" + where;
		Long totalObj = jdbc.queryForObject(countSql, Long.class, params.toArray());
		long total = totalObj == null ? 0L : totalObj;
		if (total == 0) {
			return new PageImpl<>(List.of(), pageable, 0);
		}

		String orderBy = buildOrderBy(pageable.getSort());
		String selectSql = "SELECT " + DOCUMENT_COLUMNS + " FROM ai.kb_documents" + where + orderBy
				+ " LIMIT ? OFFSET ?";

		List<Object> pageParams = new ArrayList<>(params);
		pageParams.add(pageable.getPageSize());
		pageParams.add(pageable.getOffset());

		List<KbDocument> content = jdbc.query(selectSql, (rs, rowNum) -> mapDocument(rs), pageParams.toArray());
		return new PageImpl<>(content, pageable, total);
	}

	public List<KbChunkPreview> findChunkPreviews(long documentId) {
		String sql = """
				SELECT id, chunk_index, section_title, char_count, content
				FROM ai.kb_chunks
				WHERE document_id = ?
				ORDER BY chunk_index ASC, id ASC
				""";
		return jdbc.query(sql, (rs, rowNum) -> new KbChunkPreview(
				rs.getLong("id"),
				rs.getInt("chunk_index"),
				rs.getString("section_title"),
				rs.getInt("char_count"),
				rs.getString("content")), documentId);
	}

	public int setDocumentActive(long documentId, boolean active, Instant now) {
		return jdbc.update("UPDATE ai.kb_documents SET active = ?, updated_at = ? WHERE id = ?",
				active, Timestamp.from(now), documentId);
	}

	public int deleteDocument(long documentId) {
		return jdbc.update("DELETE FROM ai.kb_documents WHERE id = ?", documentId);
	}

	/**
	 * Counts active documents whose persisted embeddings belong to a different provider, model, or
	 * dimension than the currently active embedding configuration (or legacy untracked rows).
	 */
	public long countActiveDocumentsWithIncompatibleEmbeddings(String embeddingProvider, String embeddingModel,
			int expectedDimensions) {
		Long count = jdbc.queryForObject("""
				SELECT count(*)
				FROM ai.kb_documents
				WHERE active = true
				  AND (embedding_provider IS DISTINCT FROM ?
				       OR embedding_model IS DISTINCT FROM ?
				       OR embedding_dim IS DISTINCT FROM ?)
				""", Long.class, embeddingProvider, embeddingModel, expectedDimensions);
		return count == null ? 0L : count;
	}

	/**
	 * Performs pgvector cosine similarity search over active documents indexed with the exact same
	 * embedding provider, model, and vector dimension as {@code queryVector}.
	 */
	public List<RetrievedChunk> findSimilarChunks(float[] queryVector, String embeddingProvider, String embeddingModel,
			int expectedDimensions, int limit, double minScore) {
		String vectorLiteral = VectorSql.toPgVectorLiteral(queryVector, expectedDimensions);
		String sql = """
				SELECT
				    c.id AS chunk_id,
				    c.document_id,
				    d.title AS document_title,
				    d.source_type,
				    c.chunk_index,
				    c.section_title,
				    c.content,
				    (1.0 - (c.embedding <=> CAST(? AS vector))) AS similarity_score
				FROM ai.kb_chunks c
				JOIN ai.kb_documents d ON d.id = c.document_id
				WHERE d.active = true
				  AND d.embedding_provider = ?
				  AND d.embedding_model = ?
				  AND d.embedding_dim = ?
				  AND (1.0 - (c.embedding <=> CAST(? AS vector))) >= ?
				ORDER BY c.embedding <=> CAST(? AS vector) ASC, c.id ASC
				LIMIT ?
				""";
		return jdbc.query(sql, (rs, rowNum) -> {
			double similarity = VectorSql.clampCosineSimilarity(rs.getDouble("similarity_score"));
			return new RetrievedChunk(
					rs.getLong("chunk_id"),
					rs.getLong("document_id"),
					rs.getString("document_title"),
					KbSourceType.valueOf(rs.getString("source_type")),
					rs.getInt("chunk_index"),
					rs.getString("section_title"),
					rs.getString("content"),
					similarity,
					0.0,
					similarity);
		}, vectorLiteral, embeddingProvider, embeddingModel, expectedDimensions, vectorLiteral, minScore,
				vectorLiteral, limit);
	}

	/**
	 * Performs PostgreSQL full-text search ({@code websearch_to_tsquery}) over active documents'
	 * GIN-indexed {@code search_vector}.
	 */
	public List<RetrievedChunk> findKeywordMatches(String query, int limit) {
		if (query == null || query.isBlank()) {
			return List.of();
		}
		String sql = """
				SELECT
				    c.id AS chunk_id,
				    c.document_id,
				    d.title AS document_title,
				    d.source_type,
				    c.chunk_index,
				    c.section_title,
				    c.content,
				    ts_rank_cd(c.search_vector, q.tsq) AS keyword_score
				FROM ai.kb_chunks c
				JOIN ai.kb_documents d ON d.id = c.document_id
				CROSS JOIN (SELECT websearch_to_tsquery('english', ?) AS tsq) q
				WHERE d.active = true
				  AND q.tsq IS NOT NULL
				  AND q.tsq <> ''::tsquery
				  AND c.search_vector @@ q.tsq
				ORDER BY keyword_score DESC, c.id ASC
				LIMIT ?
				""";
		return jdbc.query(sql, (rs, rowNum) -> {
			double keywordScore = rs.getDouble("keyword_score");
			return new RetrievedChunk(
					rs.getLong("chunk_id"),
					rs.getLong("document_id"),
					rs.getString("document_title"),
					KbSourceType.valueOf(rs.getString("source_type")),
					rs.getInt("chunk_index"),
					rs.getString("section_title"),
					rs.getString("content"),
					0.0,
					keywordScore,
					keywordScore);
		}, query.strip(), limit);
	}

	/**
	 * Performs PostgreSQL full-text search while also computing each hit's exact {@code pgvector}
	 * cosine similarity strictly within the matching embedding model/provider index.
	 */
	public List<RetrievedChunk> findKeywordMatchesWithSimilarity(String query, float[] queryVector,
			String embeddingProvider, String embeddingModel, int expectedDimensions, int limit) {
		return executeKeywordWithSimilarity(query, queryVector, embeddingProvider, embeddingModel, expectedDimensions,
				limit, false);
	}

	/**
	 * Relaxed OR-tokenized full-text search built from PostgreSQL's sanitized {@code plainto_tsquery}
	 * output for natural-language questions when strict AND matching returns fewer hits, scoped to
	 * the active embedding model/provider.
	 */
	public List<RetrievedChunk> findRelaxedKeywordMatchesWithSimilarity(String query, float[] queryVector,
			String embeddingProvider, String embeddingModel, int expectedDimensions, int limit) {
		return executeKeywordWithSimilarity(query, queryVector, embeddingProvider, embeddingModel, expectedDimensions,
				limit, true);
	}

	private List<RetrievedChunk> executeKeywordWithSimilarity(String query, float[] queryVector,
			String embeddingProvider, String embeddingModel, int expectedDimensions, int limit, boolean relaxedOr) {
		if (query == null || query.isBlank()) {
			return List.of();
		}
		String vectorLiteral = VectorSql.toPgVectorLiteral(queryVector, expectedDimensions);
		String tsQueryExpr = relaxedOr
				? "nullif(replace(plainto_tsquery('english', ?)::text, ' & ', ' | '), '')::tsquery"
				: "websearch_to_tsquery('english', ?)";
		String sql = """
				SELECT
				    c.id AS chunk_id,
				    c.document_id,
				    d.title AS document_title,
				    d.source_type,
				    c.chunk_index,
				    c.section_title,
				    c.content,
				    (1.0 - (c.embedding <=> CAST(? AS vector))) AS similarity_score,
				    ts_rank_cd(c.search_vector, q.tsq) AS keyword_score
				FROM ai.kb_chunks c
				JOIN ai.kb_documents d ON d.id = c.document_id
				CROSS JOIN (SELECT %s AS tsq) q
				WHERE d.active = true
				  AND d.embedding_provider = ?
				  AND d.embedding_model = ?
				  AND d.embedding_dim = ?
				  AND q.tsq IS NOT NULL
				  AND q.tsq <> ''::tsquery
				  AND c.search_vector @@ q.tsq
				ORDER BY keyword_score DESC, similarity_score DESC, c.id ASC
				LIMIT ?
				""".formatted(tsQueryExpr);
		return jdbc.query(sql, (rs, rowNum) -> {
			double similarity = VectorSql.clampCosineSimilarity(rs.getDouble("similarity_score"));
			double keywordScore = rs.getDouble("keyword_score");
			return new RetrievedChunk(
					rs.getLong("chunk_id"),
					rs.getLong("document_id"),
					rs.getString("document_title"),
					KbSourceType.valueOf(rs.getString("source_type")),
					rs.getInt("chunk_index"),
					rs.getString("section_title"),
					rs.getString("content"),
					similarity,
					keywordScore,
					keywordScore);
		}, vectorLiteral, query.strip(), embeddingProvider, embeddingModel, expectedDimensions, limit);
	}

	private static String buildOrderBy(Sort sort) {
		if (sort == null || sort.isUnsorted()) {
			return " ORDER BY created_at DESC, id DESC";
		}
		StringJoiner joiner = new StringJoiner(", ", " ORDER BY ", "");
		for (Sort.Order order : sort) {
			String col = SORT_COLUMN_MAP.get(order.getProperty());
			if (col == null) {
				throw new IllegalArgumentException("Unsupported KB sort column: " + order.getProperty());
			}
			String dir = order.isAscending() ? "ASC" : "DESC";
			joiner.add(col + " " + dir);
		}
		return joiner.toString();
	}

	private static String escapeLike(String raw) {
		return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	private static KbDocument mapDocument(ResultSet rs) throws SQLException {
		Long categoryId = toNullableLong(rs.getObject("category_id"));
		Long createdBy = toNullableLong(rs.getObject("created_by"));
		Integer embeddingDim = toNullableInteger(rs.getObject("embedding_dim"));
		return new KbDocument(
				rs.getLong("id"),
				rs.getString("title"),
				KbSourceType.valueOf(rs.getString("source_type")),
				rs.getString("file_name"),
				rs.getString("content_type"),
				categoryId,
				rs.getString("checksum_sha256"),
				rs.getBoolean("active"),
				rs.getInt("chunk_count"),
				createdBy,
				rs.getTimestamp("created_at").toInstant(),
				rs.getTimestamp("updated_at").toInstant(),
				rs.getString("embedding_provider"),
				rs.getString("embedding_model"),
				embeddingDim);
	}

	private static Long toNullableLong(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof Number num) {
			return num.longValue();
		}
		return Long.valueOf(String.valueOf(value));
	}

	private static Integer toNullableInteger(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof Number num) {
			return num.intValue();
		}
		return Integer.valueOf(String.valueOf(value));
	}

}
