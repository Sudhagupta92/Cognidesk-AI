package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import io.github.viveksadhu9725.helpdesk.common.error.RequestValidationException;
import io.github.viveksadhu9725.helpdesk.rag.DocumentTextExtractor.ExtractedDocument;

class DocumentTextExtractorTest {

	private final RagProperties defaultProps = new RagProperties("fake", 768, 300, 50, 5, 0.55, 60, 280, 1024 * 1024);

	private final DocumentTextExtractor extractor = new DocumentTextExtractor(defaultProps,
			new TextChunker(defaultProps));

	@Test
	void extractsMarkdownWithPreservedSectionHeadings() {
		String md = """
				# Student Wi-Fi Guide
				## Connect Eduroam
				Use your campus email and portal password.
				""";
		var file = new MockMultipartFile("file", "wifi-setup.md", "application/octet-stream",
				md.getBytes(StandardCharsets.UTF_8));

		ExtractedDocument doc = extractor.extract(file, null);

		assertThat(doc.title()).isEqualTo("wifi setup");
		assertThat(doc.sourceType()).isEqualTo(KbSourceType.MD);
		assertThat(doc.fileName()).isEqualTo("wifi-setup.md");
		assertThat(doc.chunks()).hasSize(1);
		assertThat(doc.chunks().get(0).sectionTitle()).isEqualTo("Connect Eduroam");
		assertThat(doc.chunks().get(0).content()).contains("campus email and portal password");
	}

	@Test
	void extractsPlainTextStrippingUtf8Bom() {
		byte[] bomAndText = ("\uFEFF  Campus library opens at 8 AM daily.  ").getBytes(StandardCharsets.UTF_8);
		var file = new MockMultipartFile("file", "../notes/library_hours.txt", "text/plain", bomAndText);

		ExtractedDocument doc = extractor.extract(file, "Library Timings");

		assertThat(doc.title()).isEqualTo("Library Timings");
		assertThat(doc.sourceType()).isEqualTo(KbSourceType.TXT);
		assertThat(doc.fileName()).isEqualTo("library_hours.txt");
		assertThat(doc.chunks()).hasSize(1);
		assertThat(doc.chunks().get(0).content()).isEqualTo("Campus library opens at 8 AM daily.");
	}

	@Test
	void extractsMultiPagePdfWithPageSectionTitles() throws IOException {
		byte[] pdfBytes = createPdf(
				"Page one explains tuition payment deadlines before semester start.",
				"Page two explains hostel room allocation and key pickup.");
		var file = new MockMultipartFile("file", "student-handbook.pdf", "application/pdf", pdfBytes);

		ExtractedDocument doc = extractor.extract(file, "Student Handbook");

		assertThat(doc.sourceType()).isEqualTo(KbSourceType.PDF);
		assertThat(doc.chunks()).hasSize(2);
		assertThat(doc.chunks().get(0).chunkIndex()).isEqualTo(0);
		assertThat(doc.chunks().get(0).sectionTitle()).isEqualTo("Page 1");
		assertThat(doc.chunks().get(0).content()).contains("tuition payment deadlines");
		assertThat(doc.chunks().get(1).chunkIndex()).isEqualTo(1);
		assertThat(doc.chunks().get(1).sectionTitle()).isEqualTo("Page 2");
		assertThat(doc.chunks().get(1).content()).contains("hostel room allocation");
	}

	@Test
	void rejectsEmptyOversizedUnsupportedCorruptAndBinaryFiles() throws IOException {
		var empty = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
		assertThatExceptionOfType(RequestValidationException.class).isThrownBy(() -> extractor.extract(empty, null));

		var smallProps = new RagProperties("fake", 768, 300, 50, 5, 0.55, 60, 280, 10);
		var strictExtractor = new DocumentTextExtractor(smallProps, new TextChunker(smallProps));
		var tooLarge = new MockMultipartFile("file", "big.txt", "text/plain", "0123456789abcdef".getBytes());
		assertThatExceptionOfType(RequestValidationException.class)
			.isThrownBy(() -> strictExtractor.extract(tooLarge, null));

		var unsupported = new MockMultipartFile("file", "doc.docx", "application/octet-stream", "abc".getBytes());
		assertThatExceptionOfType(RequestValidationException.class)
			.isThrownBy(() -> extractor.extract(unsupported, null));

		var fakePdf = new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a pdf".getBytes());
		assertThatExceptionOfType(RequestValidationException.class).isThrownBy(() -> extractor.extract(fakePdf, null));

		var corruptPdf = new MockMultipartFile("file", "bad.pdf", "application/pdf", "%PDF-1.7 corrupt".getBytes());
		assertThatExceptionOfType(RequestValidationException.class)
			.isThrownBy(() -> extractor.extract(corruptPdf, null));

		var binaryTxt = new MockMultipartFile("file", "bin.txt", "text/plain", new byte[] { 65, 0, 66 });
		assertThatExceptionOfType(RequestValidationException.class)
			.isThrownBy(() -> extractor.extract(binaryTxt, null));

		byte[] emptyTextPdf = createPdf("");
		var blankPdf = new MockMultipartFile("file", "blank.pdf", "application/pdf", emptyTextPdf);
		assertThatExceptionOfType(RequestValidationException.class)
			.isThrownBy(() -> extractor.extract(blankPdf, null));
	}

	static byte[] createPdf(String... pageTexts) throws IOException {
		try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
			for (String text : pageTexts) {
				PDPage page = new PDPage();
				doc.addPage(page);
				if (text != null && !text.isBlank()) {
					try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
						stream.beginText();
						stream.setFont(font, 12);
						stream.newLineAtOffset(50, 700);
						stream.showText(text);
						stream.endText();
					}
				}
			}
			doc.save(out);
			return out.toByteArray();
		}
	}

}
