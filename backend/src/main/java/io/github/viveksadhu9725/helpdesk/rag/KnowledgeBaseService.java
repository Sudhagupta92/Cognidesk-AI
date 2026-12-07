package io.github.viveksadhu9725.helpdesk.rag;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import io.github.viveksadhu9725.helpdesk.category.Category;
import io.github.viveksadhu9725.helpdesk.category.CategoryRepository;
import io.github.viveksadhu9725.helpdesk.common.error.FieldViolation;
import io.github.viveksadhu9725.helpdesk.common.error.NotFoundException;
import io.github.viveksadhu9725.helpdesk.common.error.RequestValidationException;
import io.github.viveksadhu9725.helpdesk.common.web.PageResponse;
import io.github.viveksadhu9725.helpdesk.rag.DocumentTextExtractor.ExtractedDocument;
import io.github.viveksadhu9725.helpdesk.rag.dto.KbDocumentDetailResponse;
import io.github.viveksadhu9725.helpdesk.rag.dto.KbDocumentResponse;
import io.github.viveksadhu9725.helpdesk.rag.dto.UpdateKbDocumentRequest;
import io.github.viveksadhu9725.helpdesk.user.AdminAccess;

/**
 * Admin-only management of knowledge base documents ({@code ai.kb_documents} and
 * {@code ai.kb_chunks}). Every operation checks in the database that the caller is still an active
 * admin ({@link AdminAccess}).
 */
@Service
public class KnowledgeBaseService {

	static final String NOT_FOUND = "Knowledge base document not found";

	private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseService.class);

	private final AdminAccess adminAccess;

	private final CategoryRepository categories;

	private final DocumentTextExtractor extractor;

	private final KnowledgeBaseIndexingService indexingService;

	private final KnowledgeBaseStore store;

	public KnowledgeBaseService(
			AdminAccess adminAccess,
			CategoryRepository categories,
			DocumentTextExtractor extractor,
			KnowledgeBaseIndexingService indexingService,
			KnowledgeBaseStore store) {
		this.adminAccess = adminAccess;
		this.categories = categories;
		this.extractor = extractor;
		this.indexingService = indexingService;
		this.store = store;
	}

	/**
	 * Extracts text from PDF, TXT, or Markdown uploads, generates embeddings, checks deduplication,
	 * and stores metadata + chunks atomically. Any validation or extraction failure aborts before
	 * database writes occur.
	 */
	@Transactional
	public KbDocumentResponse upload(long actorId, MultipartFile file, String title, Long categoryId, boolean active) {
		adminAccess.requireActiveAdmin(actorId);
		Category category = categoryId == null ? null : requireActiveCategory(categoryId);

		ExtractedDocument extracted = extractor.extract(file, title);
		KbDocument saved = indexingService.indexPreChunkedDocument(
				extracted.title(),
				extracted.sourceType(),
				extracted.fileName(),
				extracted.contentType(),
				category == null ? null : category.getId(),
				actorId,
				extracted.normalizedText(),
				extracted.chunks(),
				active);

		log.info("Admin {} uploaded KB document {} ({}, {} chunks)", actorId, saved.id(), saved.sourceType(),
				saved.chunkCount());
		return toResponse(saved, category == null ? null : new KbDocumentResponse.CategorySummary(category.getId(),
				category.getName()));
	}

	@Transactional(readOnly = true)
	public PageResponse<KbDocumentResponse> list(long actorId, Boolean active, Long categoryId, KbSourceType sourceType,
			String q, Pageable pageable) {
		adminAccess.requireActiveAdmin(actorId);
		Page<KbDocument> page = store.findDocumentsPage(active, categoryId, sourceType, q, pageable);
		Map<Long, KbDocumentResponse.CategorySummary> categoryMap = loadCategorySummaries(page.getContent());
		return PageResponse.from(page, doc -> toResponse(doc, categorySummary(categoryMap, doc)));
	}

	@Transactional(readOnly = true)
	public KbDocumentDetailResponse get(long actorId, long documentId) {
		adminAccess.requireActiveAdmin(actorId);
		KbDocument doc = findDocument(documentId);
		Map<Long, KbDocumentResponse.CategorySummary> categoryMap = loadCategorySummaries(List.of(doc));
		List<KbChunkPreview> chunks = store.findChunkPreviews(documentId);
		return new KbDocumentDetailResponse(
				doc.id(),
				doc.title(),
				doc.sourceType(),
				doc.fileName(),
				doc.contentType(),
				categorySummary(categoryMap, doc),
				doc.active(),
				doc.chunkCount(),
				doc.createdBy(),
				doc.createdAt(),
				doc.updatedAt(),
				chunks);
	}

	@Transactional
	public KbDocumentResponse update(long actorId, long documentId, UpdateKbDocumentRequest request) {
		adminAccess.requireActiveAdmin(actorId);
		KbDocument existing = findDocument(documentId);
		boolean targetActive = Boolean.TRUE.equals(request.active());
		if (targetActive != existing.active()) {
			indexingService.setActive(documentId, targetActive);
			log.info("Admin {} {} KB document {}", actorId, targetActive ? "activated" : "deactivated", documentId);
		}
		KbDocument updated = findDocument(documentId);
		Map<Long, KbDocumentResponse.CategorySummary> categoryMap = loadCategorySummaries(List.of(updated));
		return toResponse(updated, categorySummary(categoryMap, updated));
	}

	@Transactional
	public void delete(long actorId, long documentId) {
		adminAccess.requireActiveAdmin(actorId);
		KbDocument existing = findDocument(documentId);
		indexingService.deleteDocument(documentId);
		log.info("Admin {} deleted KB document {} ({})", actorId, documentId, existing.sourceType());
	}

	private KbDocument findDocument(long documentId) {
		return store.findDocumentById(documentId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
	}

	private Category requireActiveCategory(long categoryId) {
		return categories.findById(categoryId)
			.filter(Category::isActive)
			.orElseThrow(() -> new RequestValidationException(
					List.of(new FieldViolation("categoryId", "Category must refer to an active category."))));
	}

	private Map<Long, KbDocumentResponse.CategorySummary> loadCategorySummaries(Collection<KbDocument> docs) {
		List<Long> categoryIds = docs.stream()
			.map(KbDocument::categoryId)
			.filter(Objects::nonNull)
			.distinct()
			.toList();
		if (categoryIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, KbDocumentResponse.CategorySummary> summaries = new HashMap<>();
		for (Category cat : categories.findAllById(categoryIds)) {
			summaries.put(cat.getId(), new KbDocumentResponse.CategorySummary(cat.getId(), cat.getName()));
		}
		return summaries;
	}

	private static KbDocumentResponse.CategorySummary categorySummary(
			Map<Long, KbDocumentResponse.CategorySummary> categoryMap, KbDocument doc) {
		return doc.categoryId() == null ? null : categoryMap.get(doc.categoryId());
	}

	private static KbDocumentResponse toResponse(KbDocument doc, KbDocumentResponse.CategorySummary category) {
		return new KbDocumentResponse(
				doc.id(),
				doc.title(),
				doc.sourceType(),
				doc.fileName(),
				doc.contentType(),
				category,
				doc.active(),
				doc.chunkCount(),
				doc.createdBy(),
				doc.createdAt(),
				doc.updatedAt());
	}

}
