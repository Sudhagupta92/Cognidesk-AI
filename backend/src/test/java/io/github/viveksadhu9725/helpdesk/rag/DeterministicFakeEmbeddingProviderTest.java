package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DeterministicFakeEmbeddingProviderTest {

	@Test
	void producesExact768NormalizedRepeatableEmbeddings() {
		var providerA = new DeterministicFakeEmbeddingProvider(768);
		var providerB = new DeterministicFakeEmbeddingProvider(768);

		float[] first = providerA.embedDocument("Reset campus Wi-Fi password on portal");
		float[] second = providerB.embedQuery("Reset campus Wi-Fi password on portal");

		assertThat(providerA.dimensions()).isEqualTo(768);
		assertThat(providerA.isSemantic()).isFalse();
		assertThat(providerA.providerType()).isEqualTo(RagProviderType.FAKE);
		assertThat(first).hasSize(768);
		assertThat(first).containsExactly(second);
		assertThat(norm(first)).isCloseTo(1.0, within(1e-5));
	}

	@Test
	void overlappingTermsScoreHigherCosineSimilarityThanUnrelatedText() {
		var provider = new DeterministicFakeEmbeddingProvider(768);

		float[] query = provider.embedQuery("eduroam campus wifi password reset");
		float[] related = provider.embedDocument("Connect to eduroam campus wifi using your portal password");
		float[] unrelated = provider.embedDocument("Cafeteria dinner schedule and vegetarian menu timings");

		double relatedSim = cosine(query, related);
		double unrelatedSim = cosine(query, unrelated);

		assertThat(relatedSim).isGreaterThan(0.4);
		assertThat(relatedSim).isGreaterThan(unrelatedSim);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "   ", "\t\n" })
	void rejectsNullOrBlankText(String text) {
		var provider = new DeterministicFakeEmbeddingProvider(768);

		assertThatIllegalArgumentException().isThrownBy(() -> provider.embed(text));
	}

	@Test
	void ragConfigWiresFakeOrPlaceholderSemanticProviders() {
		var config = new RagConfig();

		EmbeddingProvider fake = config.embeddingProvider(new RagProperties("fake", 768, 800, 120, 5, 0.55, 60, 280));
		assertThat(fake).isInstanceOf(DeterministicFakeEmbeddingProvider.class);
		assertThat(fake.isSemantic()).isFalse();

		EmbeddingProvider gemini = config.embeddingProvider(new RagProperties("gemini", 768, 800, 120, 5, 0.55, 60, 280));
		assertThat(gemini.isSemantic()).isTrue();
		assertThat(gemini.providerType()).isEqualTo(RagProviderType.GEMINI);
		assertThatExceptionOfType(AiUnavailableException.class).isThrownBy(() -> gemini.embedQuery("test"));

		EmbeddingProvider ollama = config.embeddingProvider(new RagProperties("ollama", 768, 800, 120, 5, 0.55, 60, 280));
		assertThat(ollama.isSemantic()).isTrue();
		assertThat(ollama.providerType()).isEqualTo(RagProviderType.OLLAMA);
		assertThatExceptionOfType(AiUnavailableException.class).isThrownBy(() -> ollama.embedQuery("test"));
	}

	private static double norm(float[] vector) {
		double sum = 0.0;
		for (float v : vector) {
			sum += (double) v * v;
		}
		return Math.sqrt(sum);
	}

	private static double cosine(float[] a, float[] b) {
		double dot = 0.0;
		for (int i = 0; i < a.length; i++) {
			dot += (double) a[i] * b[i];
		}
		return dot;
	}

}
