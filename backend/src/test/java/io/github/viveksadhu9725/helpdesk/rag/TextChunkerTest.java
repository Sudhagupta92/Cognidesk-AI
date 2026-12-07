package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TextChunkerTest {

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "   ", "\r\n\t  \n  ", "# Heading Only\n\n## Empty Section\n   " })
	void returnsNoChunksForBlankTextOrEmptySections(String input) {
		var chunker = new TextChunker(200, 40);

		assertThat(chunker.chunk(input)).isEmpty();
	}

	@Test
	void preservesSectionHeadingsAndNormalizesWhitespace() {
		var chunker = new TextChunker(500, 50);
		String markdown = """
				# Helpdesk   FAQ\r
				\r
				Welcome   to\t\tcampus   support.\r
				\r
				## Wi-Fi   Setup\r
				Connect to    eduroam with your\tstudent email.\r
				\r
				\r
				### Password Reset\r
				Visit   accounts.campus.edu   to reset your password.
				""";

		List<TextChunk> chunks = chunker.chunk(markdown);

		assertThat(chunks).hasSize(3);
		assertThat(chunks.get(0).chunkIndex()).isEqualTo(0);
		assertThat(chunks.get(0).sectionTitle()).isEqualTo("Helpdesk FAQ");
		assertThat(chunks.get(0).content()).isEqualTo("Welcome to campus support.");

		assertThat(chunks.get(1).chunkIndex()).isEqualTo(1);
		assertThat(chunks.get(1).sectionTitle()).isEqualTo("Wi-Fi Setup");
		assertThat(chunks.get(1).content()).isEqualTo("Connect to eduroam with your student email.");

		assertThat(chunks.get(2).chunkIndex()).isEqualTo(2);
		assertThat(chunks.get(2).sectionTitle()).isEqualTo("Password Reset");
		assertThat(chunks.get(2).content()).isEqualTo("Visit accounts.campus.edu to reset your password.");
	}

	@Test
	void splitsLongSectionWithConfiguredOverlapAndStableIndexes() {
		var chunker = new TextChunker(65, 20);
		String body = """
				## Refund Policy
				Students requesting a tuition refund must submit form R12 before Friday.
				Approved refunds take five to seven business days to reach your bank account.
				Keep your payment receipt number ready when contacting the billing desk.
				""";

		List<TextChunk> chunks = chunker.chunk(body);

		assertThat(chunks.size()).isGreaterThanOrEqualTo(3);
		for (int i = 0; i < chunks.size(); i++) {
			TextChunk chunk = chunks.get(i);
			assertThat(chunk.chunkIndex()).isEqualTo(i);
			assertThat(chunk.sectionTitle()).isEqualTo("Refund Policy");
			assertThat(chunk.content()).isNotBlank();
			assertThat(chunk.charCount()).isEqualTo(chunk.content().length());
			assertThat(chunk.charCount()).isLessThanOrEqualTo(65);
		}

		// Adjacent chunks carry overlapping tail context rather than losing boundary words.
		String firstTailWord = chunks.get(0).content().substring(Math.max(0, chunks.get(0).content().length() - 15));
		String[] tokens = firstTailWord.trim().split("\\s+");
		String lastWord = tokens[tokens.length - 1];
		assertThat(chunks.get(1).content()).contains(lastWord);
	}

	@Test
	void handlesSingleTokenExceedingChunkSizeWithoutDroppingContent() {
		var chunker = new TextChunker(10, 2);
		String token = "abcdefghijklmnopqrstuvwxyz";

		List<TextChunk> chunks = chunker.chunk(token, "Reference");

		assertThat(chunks).isNotEmpty();
		assertThat(chunks).allSatisfy(chunk -> {
			assertThat(chunk.sectionTitle()).isEqualTo("Reference");
			assertThat(chunk.charCount()).isBetween(1, 10);
		});
		assertThat(chunks.get(0).content()).startsWith("abcdefghij");
	}

}
