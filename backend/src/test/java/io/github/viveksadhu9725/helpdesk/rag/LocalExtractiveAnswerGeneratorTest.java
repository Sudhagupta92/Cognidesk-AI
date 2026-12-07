package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.viveksadhu9725.helpdesk.rag.GroundedAnswerGenerator.GeneratedAnswer;

class LocalExtractiveAnswerGeneratorTest {

	private final RagProperties fakeProps = new RagProperties("fake", 768, 800, 120, 5, 0.55, 60, 280);

	private final LocalExtractiveAnswerGenerator generator = new LocalExtractiveAnswerGenerator(fakeProps);

	@Test
	void extractsOnlyGroundedSentencesWithExactChunkReferences() {
		var chunk = new RetrievedChunk(42L, 7L, "Wi-Fi Handbook", KbSourceType.MD, 0, "Eduroam Setup",
				"Cafeteria serves lunch at noon. Connect to eduroam using your institutional email and portal password.",
				0.78, 0.35, 0.03);

		GeneratedAnswer result = generator.generate("How do I connect to eduroam with my password?", List.of(chunk));

		assertThat(generator.isGenerativeModel()).isFalse();
		assertThat(result.answered()).isTrue();
		assertThat(result.answer()).contains("Connect to eduroam using your institutional email and portal password [1].");
		assertThat(result.answer()).doesNotContain("Cafeteria");
		assertThat(result.citedChunkIds()).containsExactly(42L);
	}

	@Test
	void declinesClearlyWhenNoChunksOrNoRelevantMatchExist() {
		GeneratedAnswer emptyResult = generator.generate("What is the hostel gate curfew?", List.of());

		assertThat(emptyResult.answered()).isFalse();
		assertThat(emptyResult.answer()).isEqualTo(LocalExtractiveAnswerGenerator.INSUFFICIENT_CONTEXT);
		assertThat(emptyResult.citedChunkIds()).isEmpty();

		var unrelatedChunk = new RetrievedChunk(9L, 3L, "Exam Rules", KbSourceType.TXT, 0, "ID Card",
				"Bring your student ID card to the exam hall.", 0.12, 0.05, 0.01);
		GeneratedAnswer lowOverlapResult = generator.generate("What is the hostel gate curfew?",
				List.of(unrelatedChunk));

		assertThat(lowOverlapResult.answered()).isFalse();
		assertThat(lowOverlapResult.citedChunkIds()).isEmpty();
	}

	@Test
	void throwsAiUnavailableWhenConfiguredForUnenabledSemanticProvider() {
		var geminiProps = new RagProperties("gemini", 768, 800, 120, 5, 0.55, 60, 280);
		var geminiGenerator = new LocalExtractiveAnswerGenerator(geminiProps);

		assertThat(geminiGenerator.isGenerativeModel()).isTrue();
		assertThatExceptionOfType(AiUnavailableException.class)
			.isThrownBy(() -> geminiGenerator.generate("Any question?", List.of()));
	}

}
