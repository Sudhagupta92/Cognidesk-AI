package io.github.viveksadhu9725.helpdesk.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class HelpdeskMailPropertiesTest {

	@Test
	void buildsPasswordResetLinkWithoutDuplicateSlashesAndUrlEncodesToken() {
		var props = new HelpdeskMailProperties(true, "helpdesk@example.com", "https://helpdesk.example.com///");

		assertThat(props.passwordResetLink("abc+def/123="))
			.isEqualTo("https://helpdesk.example.com/reset-password?token=abc%2Bdef%2F123%3D");
	}

	@Test
	void rejectsBlankFromOrInvalidBaseUrlWhenEnabled() {
		assertThatThrownBy(() -> new HelpdeskMailProperties(true, "  ", "http://localhost:5173"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("MAIL_FROM");

		assertThatThrownBy(() -> new HelpdeskMailProperties(true, "helpdesk@localhost", ""))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("APP_BASE_URL");

		assertThatThrownBy(() -> new HelpdeskMailProperties(true, "helpdesk@localhost", "ftp://example.com"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("APP_BASE_URL");
	}

	@Test
	void allowsBlankMailSettingsWhenDisabled() {
		var props = new HelpdeskMailProperties(false, "", "");
		assertThat(props.enabled()).isFalse();
	}

}
