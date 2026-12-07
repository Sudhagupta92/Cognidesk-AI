package io.github.viveksadhu9725.helpdesk.rag;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.viveksadhu9725.helpdesk.common.error.ForbiddenException;
import io.github.viveksadhu9725.helpdesk.rag.GroundedAnswerGenerator.GeneratedAnswer;
import io.github.viveksadhu9725.helpdesk.rag.dto.AskQuestionRequest;
import io.github.viveksadhu9725.helpdesk.rag.dto.AskQuestionResponse;
import io.github.viveksadhu9725.helpdesk.user.User;
import io.github.viveksadhu9725.helpdesk.user.UserRepository;

/**
 * Orchestrates authenticated RAG question answering: verifies caller activity, retrieves relevant
 * active KB chunks, generates an answer strictly from those chunks, and verifies all citations
 * against the database-backed retrieval list.
 */
@Service
public class RagAssistantService {

	static final String ACCOUNT_DISABLED = "Your account is disabled or no longer active.";

	private static final Logger log = LoggerFactory.getLogger(RagAssistantService.class);

	private final UserRepository users;

	private final RagRetrievalService retrievalService;

	private final GroundedAnswerGenerator answerGenerator;

	private final CitationMapper citationMapper;

	private final RagProperties properties;

	public RagAssistantService(
			UserRepository users,
			RagRetrievalService retrievalService,
			GroundedAnswerGenerator answerGenerator,
			CitationMapper citationMapper,
			RagProperties properties) {
		this.users = users;
		this.retrievalService = retrievalService;
		this.answerGenerator = answerGenerator;
		this.citationMapper = citationMapper;
		this.properties = properties;
	}

	@Transactional(readOnly = true)
	public AskQuestionResponse ask(long actorId, AskQuestionRequest request) {
		users.findById(actorId)
			.filter(User::isActive)
			.orElseThrow(() -> new ForbiddenException(ACCOUNT_DISABLED));

		int topK = request.topK() == null ? properties.topK() : Math.min(request.topK(), properties.topK());
		List<RetrievedChunk> retrieved = retrievalService.hybridSearch(request.question(), topK, properties.minScore());

		GeneratedAnswer generated = answerGenerator.generate(request.question(), retrieved);
		List<Citation> verifiedCitations = generated.answered()
				? citationMapper.verifyCitedChunks(retrieved, generated.citedChunkIds())
				: List.of();

		if (!generated.answered() || verifiedCitations.isEmpty()) {
			log.debug("User {} RAG query found insufficient KB context ({} retrieved chunks)", actorId,
					retrieved.size());
			String refusalAnswer = (!generated.answered() && generated.answer() != null
					&& !generated.answer().isBlank())
							? generated.answer()
							: LocalExtractiveAnswerGenerator.INSUFFICIENT_CONTEXT;
			return new AskQuestionResponse(
					request.question(),
					refusalAnswer,
					false,
					properties.provider(),
					answerGenerator.isGenerativeModel(),
					List.of());
		}

		log.debug("User {} RAG query answered with {} verified citation(s)", actorId, verifiedCitations.size());
		return new AskQuestionResponse(
				request.question(),
				generated.answer(),
				true,
				properties.provider(),
				answerGenerator.isGenerativeModel(),
				verifiedCitations);
	}

}
