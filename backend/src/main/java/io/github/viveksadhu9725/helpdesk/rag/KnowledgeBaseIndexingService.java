package io.github.viveksadhu9725.helpdesk.rag;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.viveksadhu9725.helpdesk.common.error.ConflictException;

/**
 * Chunks knowledge base documents, computes embeddings, checks content checksum deduplication,
 * and persists document metadata plus embedded chunks atomically into {@code ai.kb_documents} and
 * {@code ai.kb_chunks}.
 */
@Service
public class KnowledgeBaseIndexingService {

	static final String DUPLICATE_CONTENT = "A knowledge base document with the same content already exists.";

	private final TextChunker chunker;

	private final EmbeddingProvider embeddingProvider;

	private final KnowledgeBaseStore store;

	private final RagProperties properties;

	private final Clock clock;

	public KnowledgeBaseIndexingService(TextChunker chunker, EmbeddingProvider embeddingProvider,
			KnowledgeBaseStore store, RagProperties properties, Clock clock) {
		this.chunker = chunker;
		this.embeddingProvider = embeddingProvider;
		this.store = store;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * Chunks {@code rawText}, generates embeddings using the active {@link EmbeddingProvider}, and
	 * persists the document and its chunks transactionally.
	 */
	@Transactional
	public KbDocument indexDocument(
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			Long categoryId,
			Long createdBy,
			String rawText,
			boolean active) {
		if (title == null || title.isBlank()) {
			throw new IllegalArgumentException("Document title must not be blank.");
		}
		if (sourceType == null) {
			throw new IllegalArgumentException("Document sourceType must not be null.");
		}
		if (rawText == null || rawText.isBlank()) {
			throw new IllegalArgumentException("Document text must not be blank.");
		}

		String cleanTitle = title.strip();
		List<TextChunk> chunks = chunker.chunk(rawText, cleanTitle);
		if (chunks.isEmpty()) {
			throw new IllegalArgumentException("Document produced no non-empty chunks.");
		}
		return indexPreChunkedDocument(cleanTitle, sourceType, fileName, contentType, categoryId, createdBy,
				rawText, chunks, active);
	}

	/**
	 * Persists pre-chunked document content (for example page-aware PDF chunks) after duplicate
	 * checksum validation and embedding generation. Processing occurs before DB writes so failures
	 * leave no orphan records.
	 */
	@Transactional
	public KbDocument indexPreChunkedDocument(
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			Long categoryId,
			Long createdBy,
			String rawTextForChecksum,
			List<TextChunk> chunks,
			boolean active) {
		if (title == null || title.isBlank()) {
			throw new IllegalArgumentException("Document title must not be blank.");
		}
		if (sourceType == null) {
			throw new IllegalArgumentException("Document sourceType must not be null.");
		}
		if (rawTextForChecksum == null || rawTextForChecksum.isBlank()) {
			throw new IllegalArgumentException("Document text must not be blank.");
		}
		if (chunks == null || chunks.isEmpty()) {
			throw new IllegalArgumentException("Document produced no non-empty chunks.");
		}

		String cleanTitle = title.strip();
		String cleanFileName = normalizeNullable(fileName);
		String cleanContentType = normalizeNullable(contentType);
		String checksum = sha256Hex(rawTextForChecksum.strip());

		if (store.existsByChecksumSha256(checksum)) {
			throw new ConflictException(DUPLICATE_CONTENT);
		}

		if (embeddingProvider.dimensions() != properties.embeddingDim()) {
			throw new IllegalStateException("Embedding provider dimension (" + embeddingProvider.dimensions()
					+ ") does not match configured EMBEDDING_DIM (" + properties.embeddingDim() + ").");
		}

		List<String> chunkInputs = chunks.stream()
			.map(chunk -> formatForEmbedding(cleanTitle, chunk))
			.toList();
		List<float[]> embeddings = embeddingProvider.embedAll(chunkInputs, EmbeddingProvider.TaskType.DOCUMENT);

		String providerKey = embeddingProvider.providerType().name().toLowerCase(Locale.ROOT);
		String modelId = embeddingProvider.modelId();
		int dimensions = properties.embeddingDim();

		Instant now = Instant.now(clock);
		KbDocument saved = store.insertDocument(
				cleanTitle,
				sourceType,
				cleanFileName,
				cleanContentType,
				categoryId,
				checksum,
				active,
				chunks.size(),
				createdBy,
				providerKey,
				modelId,
				dimensions,
				now);
		store.insertChunks(saved.id(), chunks, embeddings, dimensions, now);
		return saved;
	}

	@Transactional(readOnly = true)
	public Optional<KbDocument> findById(long documentId) {
		return store.findDocumentById(documentId);
	}

	@Transactional(readOnly = true)
	public List<KbDocument> listDocuments(boolean includeInactive) {
		return store.listDocuments(includeInactive);
	}

	@Transactional
	public boolean setActive(long documentId, boolean active) {
		return store.setDocumentActive(documentId, active, Instant.now(clock)) > 0;
	}

	@Transactional
	public boolean deleteDocument(long documentId) {
		return store.deleteDocument(documentId) > 0;
	}

	private static String formatForEmbedding(String docTitle, TextChunk chunk) {
		if (chunk.sectionTitle().isEmpty() || chunk.sectionTitle().equals(docTitle)) {
			return docTitle + "\n" + chunk.content();
		}
		return docTitle + " - " + chunk.sectionTitle() + "\n" + chunk.content();
	}

	private static String normalizeNullable(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.strip();
	}

	private static String sha256Hex(String input) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 unavailable in JVM", ex);
		}
	}

}
