package io.github.viveksadhu9725.helpdesk.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class GeminiPropertiesTest {

	@Test
	void validatesBoundsAndRedactsApiKeyInToString() {
		var props = new GeminiProperties("  secret-test-key-value  ", " gemini-3.5-flash-lite ", " gemini-embedding-2 ",
				15_000, 0.2, 1024);

		assertThat(props.hasApiKey()).isTrue();
		assertThat(props.chatModel()).isEqualTo("gemini-3.5-flash-lite");
		assertThat(props.embedModel()).isEqualTo("gemini-embedding-2");
		assertThat(props.toString()).doesNotContain("secret-test-key-value");
		assertThat(props.toString()).contains("[REDACTED]");

		var noKey = GeminiProperties.withDefaults();
		assertThat(noKey.hasApiKey()).isFalse();
		assertThat(noKey.toString()).contains("[EMPTY]");
	}

	@Test
	void rejectsInvalidModelNamesTimeoutsAndGenerationBounds() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new GeminiProperties("k", "   ", "gemini-embedding-2", 5000, 0.1, 512));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new GeminiProperties("k", "gemini-3.5-flash-lite", "", 5000, 0.1, 512));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new GeminiProperties("k", "gemini-3.5-flash-lite", "gemini-embedding-2", 50, 0.1, 512));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new GeminiProperties("k", "gemini-3.5-flash-lite", "gemini-embedding-2", 5000, -0.1, 512));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> new GeminiProperties("k", "gemini-3.5-flash-lite", "gemini-embedding-2", 5000, 0.1, 32));
	}

}
