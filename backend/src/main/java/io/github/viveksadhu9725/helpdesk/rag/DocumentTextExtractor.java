package io.github.viveksadhu9725.helpdesk.rag;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import io.github.viveksadhu9725.helpdesk.common.error.FieldViolation;
import io.github.viveksadhu9725.helpdesk.common.error.RequestValidationException;

/**
 * Validates uploaded knowledge base files ({@code .pdf}, {@code .txt}, {@code .md}) and extracts
 * normalized text chunks ready for embedding.
 */
@Component
public class DocumentTextExtractor {

	private static final Set<String> REJECTED_MIME_PREFIXES = Set.of("image/", "video/", "audio/");

	private final RagProperties properties;

	private final TextChunker chunker;

	public DocumentTextExtractor(RagProperties properties, TextChunker chunker) {
		this.properties = properties;
		this.chunker = chunker;
	}

	public ExtractedDocument extract(MultipartFile file, String titleOverride) {
		if (file == null || file.isEmpty() || file.getSize() == 0) {
			throw invalidFile("Uploaded file must not be empty.");
		}
		if (file.getSize() > properties.maxFileSizeBytes()) {
			long maxMb = Math.max(1, properties.maxFileSizeBytes() / (1024 * 1024));
			throw invalidFile("File exceeds the maximum allowed size of " + maxMb + " MB.");
		}

		String safeFileName = sanitizeFileName(file.getOriginalFilename());
		KbSourceType sourceType = detectAndValidateSourceType(safeFileName, file.getContentType());
		String resolvedTitle = resolveTitle(titleOverride, safeFileName);
		String normalizedContentType = normalizeContentType(file.getContentType(), sourceType);

		byte[] bytes = readBytes(file);
		return switch (sourceType) {
			case PDF -> extractPdf(bytes, safeFileName, normalizedContentType, resolvedTitle);
			case TXT, MD -> extractPlainText(bytes, sourceType, safeFileName, normalizedContentType, resolvedTitle);
			case ARTICLE -> throw invalidFile("Unsupported upload format.");
		};
	}

	private ExtractedDocument extractPdf(byte[] bytes, String fileName, String contentType, String title) {
		if (!hasPdfHeader(bytes)) {
			throw invalidFile("File does not appear to be a valid PDF document.");
		}
		List<TextChunk> chunks = new ArrayList<>();
		StringBuilder fullText = new StringBuilder();
		int nextIndex = 0;

		try (PDDocument pdf = Loader.loadPDF(bytes)) {
			if (pdf.isEncrypted()) {
				throw invalidFile("Encrypted PDF documents are not supported. Upload an unencrypted PDF.");
			}
			int pageCount = pdf.getNumberOfPages();
			if (pageCount <= 0) {
				throw invalidFile("PDF document contains no readable pages.");
			}
			PDFTextStripper stripper = new PDFTextStripper();
			stripper.setSortByPosition(true);

			for (int page = 1; page <= pageCount; page++) {
				stripper.setStartPage(page);
				stripper.setEndPage(page);
				String pageText = stripBom(stripper.getText(pdf));
				if (pageText.isBlank()) {
					continue;
				}
				if (fullText.length() > 0) {
					fullText.append("\n\n");
				}
				fullText.append(pageText.strip());

				List<TextChunk> pageChunks = chunker.chunk(pageText, "Page " + page);
				for (TextChunk chunk : pageChunks) {
					String sectionTitle = chunk.sectionTitle().isEmpty() ? "Page " + page : chunk.sectionTitle();
					chunks.add(new TextChunk(nextIndex++, sectionTitle, chunk.content(), chunk.charCount()));
				}
			}
		}
		catch (RequestValidationException ex) {
			throw ex;
		}
		catch (IOException ex) {
			throw invalidFile("Unable to read PDF document. Ensure it is a valid, unencrypted PDF.");
		}

		if (chunks.isEmpty() || fullText.isEmpty()) {
			throw invalidFile("Document contains no extractable text.");
		}
		return new ExtractedDocument(title, KbSourceType.PDF, fileName, contentType, fullText.toString(),
				List.copyOf(chunks));
	}

	private ExtractedDocument extractPlainText(byte[] bytes, KbSourceType sourceType, String fileName,
			String contentType, String title) {
		for (byte b : bytes) {
			if (b == 0) {
				throw invalidFile("Text document appears to contain binary data.");
			}
		}
		String decoded;
		try {
			decoded = StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(bytes))
				.toString();
		}
		catch (CharacterCodingException ex) {
			throw invalidFile("Text file must be valid UTF-8 encoded text.");
		}

		String cleaned = stripBom(decoded).strip();
		if (cleaned.isEmpty()) {
			throw invalidFile("Document contains no extractable text.");
		}

		List<TextChunk> chunks = chunker.chunk(cleaned, title);
		if (chunks.isEmpty()) {
			throw invalidFile("Document contains no extractable text.");
		}
		return new ExtractedDocument(title, sourceType, fileName, contentType, cleaned, chunks);
	}

	private static byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw invalidFile("Unable to read uploaded file.");
		}
	}

	private static KbSourceType detectAndValidateSourceType(String fileName, String rawContentType) {
		String mime = rawContentType == null ? "" : rawContentType.strip().toLowerCase(Locale.ROOT);
		for (String badPrefix : REJECTED_MIME_PREFIXES) {
			if (mime.startsWith(badPrefix)) {
				throw invalidFile("Unsupported content type. Allowed formats: PDF, TXT, and Markdown (.md).");
			}
		}

		String lowerName = fileName.toLowerCase(Locale.ROOT);
		if (lowerName.endsWith(".pdf")) {
			if (!mime.isEmpty() && !mime.contains("pdf") && !mime.equals("application/octet-stream")) {
				throw invalidFile("File extension .pdf does not match the uploaded content type.");
			}
			return KbSourceType.PDF;
		}
		if (lowerName.endsWith(".md") || lowerName.endsWith(".markdown")) {
			return KbSourceType.MD;
		}
		if (lowerName.endsWith(".txt")) {
			if (!mime.isEmpty() && !mime.startsWith("text/") && !mime.equals("application/octet-stream")) {
				throw invalidFile("File extension .txt does not match the uploaded content type.");
			}
			return KbSourceType.TXT;
		}
		throw invalidFile("Unsupported file type. Allowed formats: PDF (.pdf), TXT (.txt), and Markdown (.md).");
	}

	private static String sanitizeFileName(String rawFilename) {
		if (rawFilename == null || rawFilename.isBlank()) {
			throw invalidFile("File name is required.");
		}
		String stripped = rawFilename.replace('\\', '/');
		int lastSlash = stripped.lastIndexOf('/');
		String baseName = (lastSlash >= 0 ? stripped.substring(lastSlash + 1) : stripped).strip();
		if (baseName.isEmpty()) {
			throw invalidFile("File name is required.");
		}
		if (baseName.length() > 255) {
			throw invalidFile("File name must be at most 255 characters long.");
		}
		return baseName;
	}

	private static String resolveTitle(String titleOverride, String fileName) {
		if (titleOverride != null && !titleOverride.isBlank()) {
			String clean = titleOverride.strip();
			if (clean.length() > 200) {
				throw new RequestValidationException(
						List.of(new FieldViolation("title", "Title must be at most 200 characters long.")));
			}
			return clean;
		}
		int dot = fileName.lastIndexOf('.');
		String base = (dot > 0 ? fileName.substring(0, dot) : fileName).replace('-', ' ').replace('_', ' ').strip();
		if (base.isEmpty()) {
			throw new RequestValidationException(
					List.of(new FieldViolation("title", "Document title could not be derived; please provide a title.")));
		}
		return base.length() > 200 ? base.substring(0, 200).strip() : base;
	}

	private static String normalizeContentType(String rawContentType, KbSourceType sourceType) {
		if (rawContentType != null && !rawContentType.isBlank()) {
			String trimmed = rawContentType.strip();
			return trimmed.length() > 100 ? trimmed.substring(0, 100).strip() : trimmed;
		}
		return switch (sourceType) {
			case PDF -> "application/pdf";
			case MD -> "text/markdown";
			case TXT -> "text/plain";
			case ARTICLE -> "text/plain";
		};
	}

	private static boolean hasPdfHeader(byte[] bytes) {
		return bytes.length >= 5
				&& bytes[0] == '%'
				&& bytes[1] == 'P'
				&& bytes[2] == 'D'
				&& bytes[3] == 'F'
				&& bytes[4] == '-';
	}

	private static String stripBom(String text) {
		if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
			return text.substring(1);
		}
		return text == null ? "" : text;
	}

	private static RequestValidationException invalidFile(String message) {
		return new RequestValidationException(List.of(new FieldViolation("file", message)));
	}

	public record ExtractedDocument(
			String title,
			KbSourceType sourceType,
			String fileName,
			String contentType,
			String normalizedText,
			List<TextChunk> chunks) {
	}

}
