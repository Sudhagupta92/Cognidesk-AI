package io.github.viveksadhu9725.helpdesk.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic grounded answer builder used when {@code LLM_PROVIDER=fake}.
 *
 * <p><strong>Important limitation:</strong> this component performs extractive sentence selection
 * purely from retrieved database chunks without calling a generative semantic LLM. Every claim
 * returned is taken directly from retrieved chunks, and when no sufficiently relevant match is
 * found it declines cleanly rather than inventing unsupported text.
 */
public class LocalExtractiveAnswerGenerator implements GroundedAnswerGenerator {

	static final String INSUFFICIENT_CONTEXT = "The knowledge base does not contain sufficient information to answer your question. "
			+ "Please submit a support ticket if you need further assistance.";

	private static final int MAX_SENTENCES = 3;

	private static final Pattern WORD_PATTERN = Pattern.compile("[\\p{L}\\p{N}]{2,}");

	private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?])\\s+|\\R+");

	private static final Set<String> STOPWORDS = Set.of(
			"about", "after", "all", "also", "an", "and", "any", "are", "as", "at", "be", "because",
			"been", "before", "being", "between", "both", "but", "by", "can", "could", "did", "do",
			"does", "doing", "done", "during", "each", "few", "for", "from", "further", "get", "had",
			"has", "have", "having", "help", "here", "how", "if", "in", "into", "is", "it", "its",
			"just", "may", "me", "might", "more", "most", "must", "my", "need", "no", "not", "now",
			"of", "off", "on", "once", "only", "or", "other", "our", "out", "over", "own", "please",
			"same", "shall", "should", "so", "some", "such", "tell", "than", "that", "the", "their",
			"them", "then", "there", "these", "they", "this", "those", "through", "to", "too",
			"under", "until", "up", "use", "very", "was", "we", "were", "what", "when", "where",
			"which", "while", "who", "whom", "why", "will", "with", "would", "you", "your");

	private final RagProperties properties;

	public LocalExtractiveAnswerGenerator(RagProperties properties) {
		this.properties = properties;
	}

	@Override
	public RagProviderType providerType() {
		return properties.providerType();
	}

	@Override
	public boolean isGenerativeModel() {
		return properties.providerType() != RagProviderType.FAKE;
	}

	@Override
	public GeneratedAnswer generate(String question, List<RetrievedChunk> retrievedChunks) {
		if (properties.providerType() != RagProviderType.FAKE) {
			throw new AiUnavailableException("Semantic answer provider '" + properties.provider()
					+ "' is not enabled yet. Set LLM_PROVIDER=fake for local grounded mode.");
		}
		if (question == null || question.isBlank() || retrievedChunks == null || retrievedChunks.isEmpty()) {
			return insufficientContext();
		}

		Set<String> queryTerms = extractContentTerms(question);
		List<ScoredSentence> candidates = rankSentences(retrievedChunks, queryTerms);
		if (candidates.isEmpty()) {
			return insufficientContext();
		}

		int requiredOverlap = queryTerms.isEmpty() ? 0
				: (queryTerms.size() <= 2 ? 1 : Math.max(2, (int) Math.ceil(queryTerms.size() * 0.4)));
		boolean hasMeaningfulMatch = candidates.stream()
			.anyMatch(s -> s.chunk().similarityScore() >= properties.minScore()
					|| s.chunkOverlap() >= requiredOverlap
					|| s.overlapCount() >= requiredOverlap);
		if (!hasMeaningfulMatch) {
			return insufficientContext();
		}

		List<ScoredSentence> selected = selectDistinctSentences(candidates, queryTerms);
		if (selected.isEmpty()) {
			return insufficientContext();
		}

		Map<Long, Integer> chunkRefNumbers = new LinkedHashMap<>();
		for (ScoredSentence item : selected) {
			chunkRefNumbers.computeIfAbsent(item.chunk().chunkId(), id -> chunkRefNumbers.size() + 1);
		}

		StringBuilder answer = new StringBuilder();
		for (int i = 0; i < selected.size(); i++) {
			ScoredSentence item = selected.get(i);
			if (i > 0) {
				answer.append(' ');
			}
			int refNum = chunkRefNumbers.get(item.chunk().chunkId());
			answer.append(attachReference(item.sentence(), refNum));
		}

		return new GeneratedAnswer(answer.toString(), true, List.copyOf(chunkRefNumbers.keySet()));
	}

	private List<ScoredSentence> rankSentences(List<RetrievedChunk> chunks, Set<String> queryTerms) {
		List<ScoredSentence> scored = new ArrayList<>();
		for (int rank = 0; rank < chunks.size(); rank++) {
			RetrievedChunk chunk = chunks.get(rank);
			if (chunk == null || chunk.content() == null || chunk.content().isBlank()) {
				continue;
			}
			Set<String> chunkTerms = extractContentTerms(
					chunk.documentTitle() + " " + chunk.sectionTitle() + " " + chunk.content());
			int chunkOverlap = countTermOverlap(queryTerms, chunkTerms);
			String[] rawSentences = SENTENCE_SPLIT.split(chunk.content().strip());
			for (int pos = 0; pos < rawSentences.length; pos++) {
				String cleanSentence = rawSentences[pos].replaceAll("\\s+", " ").strip();
				if (cleanSentence.isEmpty()) {
					continue;
				}
				Set<String> sentenceTerms = extractContentTerms(cleanSentence);
				int sentenceOverlap = countTermOverlap(queryTerms, sentenceTerms);
				if (sentenceOverlap == 0 && chunk.similarityScore() < properties.minScore()) {
					continue;
				}
				double score = sentenceOverlap * 10.0 + chunkOverlap * 1.5 + chunk.similarityScore() * 2.0
						+ chunk.keywordScore() - rank * 0.25;
				scored.add(new ScoredSentence(chunk, cleanSentence, sentenceOverlap, chunkOverlap, score, rank, pos));
			}
		}
		scored.sort(Comparator.comparingDouble(ScoredSentence::score)
			.reversed()
			.thenComparingInt(ScoredSentence::chunkRank)
			.thenComparingInt(ScoredSentence::sentencePos));
		return scored;
	}

	private static List<ScoredSentence> selectDistinctSentences(List<ScoredSentence> ranked, Set<String> queryTerms) {
		List<ScoredSentence> chosen = new ArrayList<>();
		Set<String> seenText = new LinkedHashSet<>();
		for (ScoredSentence candidate : ranked) {
			if (!queryTerms.isEmpty() && candidate.overlapCount() == 0 && !chosen.isEmpty()) {
				continue;
			}
			String key = candidate.sentence().toLowerCase(Locale.ROOT);
			if (seenText.add(key)) {
				chosen.add(candidate);
				if (chosen.size() >= MAX_SENTENCES) {
					break;
				}
			}
		}
		return chosen;
	}

	private static Set<String> extractContentTerms(String text) {
		Set<String> terms = new LinkedHashSet<>();
		Matcher matcher = WORD_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
		while (matcher.find()) {
			String token = matcher.group();
			if (!STOPWORDS.contains(token)) {
				terms.add(token);
			}
		}
		return terms;
	}

	private static int countTermOverlap(Set<String> queryTerms, Set<String> sentenceTerms) {
		int count = 0;
		for (String qTerm : queryTerms) {
			if (sentenceTerms.contains(qTerm) || matchesStemPrefix(qTerm, sentenceTerms)) {
				count++;
			}
		}
		return count;
	}

	private static boolean matchesStemPrefix(String qTerm, Set<String> sentenceTerms) {
		if (qTerm.length() < 4) {
			return false;
		}
		String stem = qTerm.substring(0, Math.min(qTerm.length(), 5));
		for (String sTerm : sentenceTerms) {
			if (sTerm.length() >= 4 && (sTerm.startsWith(stem) || qTerm.startsWith(sTerm.substring(0, Math.min(sTerm.length(), 5))))) {
				return true;
			}
		}
		return false;
	}

	private static String attachReference(String sentence, int refNum) {
		char last = sentence.charAt(sentence.length() - 1);
		if (last == '.' || last == '!' || last == '?') {
			return sentence.substring(0, sentence.length() - 1) + " [" + refNum + "]" + last;
		}
		return sentence + " [" + refNum + "].";
	}

	private static GeneratedAnswer insufficientContext() {
		return new GeneratedAnswer(INSUFFICIENT_CONTEXT, false, List.of());
	}

	private record ScoredSentence(
			RetrievedChunk chunk,
			String sentence,
			int overlapCount,
			int chunkOverlap,
			double score,
			int chunkRank,
			int sentencePos) {
	}

}
