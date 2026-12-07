package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RagPropertiesTest {

	@Test
	void acceptsValidConfigurationAndNormalizesProvider() {
		var props = new RagProperties(" FAKE ", 768, 800, 120, 5, 0.55, 60, 280);

		assertThat(props.provider()).isEqualTo("fake");
		assertThat(props.providerType()).isEqualTo(RagProviderType.FAKE);
		assertThat(props.embeddingDim()).isEqualTo(768);
		assertThat(props.chunkSize()).isEqualTo(800);
		assertThat(props.chunkOverlap()).isEqualTo(120);
		assertThat(props.topK()).isEqualTo(5);
		assertThat(props.minScore()).isEqualTo(0.55);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "   ", "openai", "bedrock" })
	void rejectsUnknownOrBlankProvider(String provider) {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new RagProperties(provider, 768, 800, 120, 5, 0.55, 60, 280));
	}

	@Test
	void acceptsReservedSemanticProviderNamesInConfiguration() {
		assertThat(new RagProperties("gemini", 768, 800, 120, 5, 0.55, 60, 280).providerType())
			.isEqualTo(RagProviderType.GEMINI);
		assertThat(new RagProperties("OLLAMA", 768, 800, 120, 5, 0.55, 60, 280).providerType())
			.isEqualTo(RagProviderType.OLLAMA);
	}

	@Test
	void rejectsInvalidNumericBounds() {
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 0, 800, 120, 5, 0.55, 60, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 0, 0, 5, 0.55, 60, 280));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new RagProperties("fake", 768, 100, 100, 5, 0.55, 60, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 100, -1, 5, 0.55, 60, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 0, 0.55, 60, 280));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 5, 1.1, 60, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 5, -0.1, 60, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 5, 0.55, 0, 280));
		assertThatIllegalArgumentException().isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 5, 0.55, 60, 10));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new RagProperties("fake", 768, 800, 120, 5, 0.55, 60, 280, 0));
	}

}
