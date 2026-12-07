package io.github.viveksadhu9725.helpdesk.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Splits knowledge base documents into size-bounded overlapping chunks while preserving section
 * headings and removing unnecessary whitespace.
 */
@Service
public class TextChunker {

	private static final Pattern MARKDOWN_HEADING = Pattern.compile("^#{1,6}\\s+(.+?)\\s*#*$");

	private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t\\x0B\\f]+");

	private static final int MAX_SECTION_TITLE_LENGTH = 200;

	private final int chunkSize;

	private final int chunkOverlap;

	@Autowired
	public TextChunker(RagProperties properties) {
		this(properties.chunkSize(), properties.chunkOverlap());
	}

	public TextChunker(int chunkSize, int chunkOverlap) {
		if (chunkSize <= 0) {
			throw new IllegalArgumentException("chunkSize must be positive.");
		}
		if (chunkOverlap < 0 || chunkOverlap >= chunkSize) {
			throw new IllegalArgumentException("chunkOverlap must be >= 0 and less than chunkSize.");
		}
		this.chunkSize = chunkSize;
		this.chunkOverlap = chunkOverlap;
	}

	public List<TextChunk> chunk(String text) {
		return chunk(text, "");
	}

	/**
	 * Parses headings when present, normalizes whitespace, splits sections into overlapping chunks,
	 * drops any empty segments, and assigns contiguous {@code 0..N-1} chunk indexes.
	 */
	public List<TextChunk> chunk(String text, String defaultSectionTitle) {
		if (text == null || text.isBlank()) {
			return List.of();
		}

		String fallbackTitle = normalizeSectionTitle(defaultSectionTitle);
		List<Section> sections = extractSections(text, fallbackTitle);
		List<TextChunk> result = new ArrayList<>();
		int chunkIndex = 0;

		for (Section section : sections) {
			if (section.body().isBlank()) {
				continue;
			}
			List<String> slices = splitWithOverlap(section.body());
			for (String slice : slices) {
				String cleaned = slice.strip();
				if (!cleaned.isEmpty()) {
					result.add(new TextChunk(chunkIndex++, section.title(), cleaned, cleaned.length()));
				}
			}
		}
		return List.copyOf(result);
	}

	private List<Section> extractSections(String rawText, String fallbackTitle) {
		String normalizedLines = rawText.replace("\r\n", "\n").replace('\r', '\n');
		String[] lines = normalizedLines.split("\n", -1);

		List<Section> sections = new ArrayList<>();
		String currentTitle = fallbackTitle;
		StringBuilder currentBody = new StringBuilder();
		boolean previousBlank = false;

		for (String rawLine : lines) {
			String collapsed = MULTI_SPACE.matcher(rawLine).replaceAll(" ").strip();
			Matcher headingMatcher = MARKDOWN_HEADING.matcher(collapsed);
			if (headingMatcher.matches()) {
				flushSection(sections, currentTitle, currentBody);
				currentTitle = normalizeSectionTitle(headingMatcher.group(1));
				currentBody.setLength(0);
				previousBlank = false;
				continue;
			}

			if (collapsed.isEmpty()) {
				if (currentBody.length() > 0 && !previousBlank) {
					currentBody.append("\n\n");
				}
				previousBlank = true;
			}
			else {
				if (currentBody.length() > 0 && !previousBlank) {
					currentBody.append('\n');
				}
				currentBody.append(collapsed);
				previousBlank = false;
			}
		}

		flushSection(sections, currentTitle, currentBody);
		return sections;
	}

	private static void flushSection(List<Section> sections, String title, StringBuilder body) {
		String cleaned = body.toString().strip();
		if (!cleaned.isEmpty()) {
			sections.add(new Section(title, cleaned));
		}
	}

	private List<String> splitWithOverlap(String body) {
		if (body.length() <= chunkSize) {
			return List.of(body);
		}

		List<String> chunks = new ArrayList<>();
		int start = 0;
		int len = body.length();

		while (start < len) {
			while (start < len && Character.isWhitespace(body.charAt(start))) {
				start++;
			}
			if (start >= len) {
				break;
			}

			int maxEnd = Math.min(len, start + chunkSize);
			int end = maxEnd == len ? len : findSplitPoint(body, start, maxEnd);
			String slice = body.substring(start, end).strip();
			if (!slice.isEmpty()) {
				chunks.add(slice);
			}
			if (end >= len) {
				break;
			}

			int nextStart = computeNextStart(body, start, end);
			start = Math.max(nextStart, start + 1);
		}
		return chunks;
	}

	private int findSplitPoint(String text, int start, int maxEnd) {
		int minAccept = start + Math.max(1, chunkSize / 2);

		int paragraphBreak = text.lastIndexOf("\n\n", maxEnd);
		if (paragraphBreak >= minAccept) {
			return paragraphBreak;
		}

		for (int i = maxEnd - 1; i >= minAccept; i--) {
			char ch = text.charAt(i);
			if ((ch == '.' || ch == '?' || ch == '!') && i + 1 < maxEnd && Character.isWhitespace(text.charAt(i + 1))) {
				return i + 1;
			}
		}

		int lineBreak = text.lastIndexOf('\n', maxEnd - 1);
		if (lineBreak >= minAccept) {
			return lineBreak;
		}

		int space = text.lastIndexOf(' ', maxEnd - 1);
		if (space > start) {
			return space;
		}
		return maxEnd;
	}

	private int computeNextStart(String text, int currentStart, int currentEnd) {
		if (chunkOverlap == 0) {
			return currentEnd;
		}
		int rawNext = Math.max(currentStart + 1, currentEnd - chunkOverlap);
		if (rawNext >= currentEnd) {
			return currentEnd;
		}
		// Snap forward past a partial word so overlap begins cleanly at a word boundary when possible.
		if (rawNext > 0 && !Character.isWhitespace(text.charAt(rawNext - 1))
				&& !Character.isWhitespace(text.charAt(rawNext))) {
			int nextSpace = text.indexOf(' ', rawNext);
			if (nextSpace > rawNext && nextSpace < currentEnd) {
				return nextSpace + 1;
			}
		}
		return rawNext;
	}

	private static String normalizeSectionTitle(String rawTitle) {
		if (rawTitle == null || rawTitle.isBlank()) {
			return "";
		}
		String collapsed = MULTI_SPACE.matcher(rawTitle).replaceAll(" ").strip();
		if (collapsed.length() <= MAX_SECTION_TITLE_LENGTH) {
			return collapsed;
		}
		return collapsed.substring(0, MAX_SECTION_TITLE_LENGTH).strip();
	}

	private record Section(String title, String body) {
	}

}
