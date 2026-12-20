package io.github.viveksadhu9725.helpdesk.mail;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * Outbound application mail and frontend link configuration bound from {@code helpdesk.mail.*}.
 */
@ConfigurationProperties("helpdesk.mail")
public record HelpdeskMailProperties(boolean enabled, String from, String appBaseUrl, String provider,
		String brevoApiKey, int timeoutMs, String smtpUsername, String smtpPassword) {

	@ConstructorBinding
	public HelpdeskMailProperties {
		from = from == null ? "" : from.strip();
		appBaseUrl = normalizeBaseUrl(appBaseUrl, enabled);
		provider = (provider == null || provider.isBlank()) ? "smtp" : provider.strip().toLowerCase();
		if (!provider.equals("smtp") && !provider.equals("mailpit") && !provider.equals("brevo")
				&& !provider.equals("brevo-api")) {
			throw new IllegalArgumentException("MAIL_PROVIDER must be mailpit, brevo, or brevo-api.");
		}
		brevoApiKey = brevoApiKey == null ? "" : brevoApiKey.strip();
		smtpUsername = smtpUsername == null ? "" : smtpUsername.strip();
		smtpPassword = smtpPassword == null ? "" : smtpPassword;
		timeoutMs = timeoutMs <= 0 ? 10_000 : timeoutMs;
		if (enabled && from.isBlank()) {
			throw new IllegalArgumentException("MAIL_FROM must not be blank when MAIL_ENABLED=true.");
		}
		if (enabled && provider.equals("brevo") && from.equalsIgnoreCase("helpdesk@localhost")) {
			throw new IllegalArgumentException("MAIL_FROM must be a verified Brevo sender when MAIL_PROVIDER=brevo.");
		}
	}

	public HelpdeskMailProperties(boolean enabled, String from, String appBaseUrl) {
		this(enabled, from, appBaseUrl, "smtp", "", 10_000, "", "");
	}

	public HelpdeskMailProperties(boolean enabled, String from, String appBaseUrl, String provider,
			String brevoApiKey, int timeoutMs) {
		this(enabled, from, appBaseUrl, provider, brevoApiKey, timeoutMs, "", "");
	}

	/**
	 * Builds the clickable password reset URL targeting the frontend SPA {@code /reset-password}
	 * route without exposing the token outside the URL query parameter returned to the email body.
	 */
	public String passwordResetLink(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			throw new IllegalArgumentException("rawToken must not be blank.");
		}
		String encoded = java.net.URLEncoder.encode(rawToken, java.nio.charset.StandardCharsets.UTF_8);
		return appBaseUrl + "/reset-password?token=" + encoded;
	}

	private static String normalizeBaseUrl(String rawUrl, boolean enabled) {
		if (rawUrl == null || rawUrl.isBlank()) {
			if (enabled) {
				throw new IllegalArgumentException("APP_BASE_URL must not be blank when MAIL_ENABLED=true.");
			}
			return "";
		}
		String stripped = rawUrl.strip();
		while (stripped.endsWith("/")) {
			stripped = stripped.substring(0, stripped.length() - 1);
		}
		URI parsed;
		try {
			parsed = URI.create(stripped);
		}
		catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException("APP_BASE_URL must be a valid http or https URL.");
		}
		String scheme = parsed.getScheme();
		if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
				|| parsed.getHost() == null || parsed.getHost().isBlank()) {
			throw new IllegalArgumentException("APP_BASE_URL must be a valid http or https URL.");
		}
		return stripped;
	}

}
