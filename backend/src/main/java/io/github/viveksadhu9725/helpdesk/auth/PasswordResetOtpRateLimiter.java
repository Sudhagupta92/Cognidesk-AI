package io.github.viveksadhu9725.helpdesk.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Component;

/**
 * Rate limiter protecting OTP forgot-password, verify-otp, and reset-password endpoints.
 */
@Component
public class PasswordResetOtpRateLimiter {

	static final int MAX_FORGOT_PER_EMAIL_AND_IP = 5;

	static final int MAX_FORGOT_PER_IP = 20;

	static final int MAX_VERIFY_PER_IP = 10;

	static final int MAX_RESET_PER_IP = 10;

	static final Duration WINDOW = Duration.ofMinutes(15);

	private final Clock clock;

	private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();

	private volatile Instant nextCleanup;

	public PasswordResetOtpRateLimiter(Clock clock) {
		this.clock = clock;
		this.nextCleanup = clock.instant().plus(WINDOW);
	}

	public LoginRateLimiter.Decision tryAcquireForgot(String clientIp, String normalizedEmail) {
		LoginRateLimiter.Decision ipDecision = acquire("otp-forgot-ip:" + normalizeKeyPart(clientIp), MAX_FORGOT_PER_IP);
		if (!ipDecision.allowed()) {
			return ipDecision;
		}
		return acquire("otp-forgot-ip-email:" + normalizeKeyPart(clientIp) + ":" + normalizeKeyPart(normalizedEmail),
				MAX_FORGOT_PER_EMAIL_AND_IP);
	}

	public LoginRateLimiter.Decision tryAcquireVerify(String clientIp) {
		return acquire("otp-verify-ip:" + normalizeKeyPart(clientIp), MAX_VERIFY_PER_IP);
	}

	public LoginRateLimiter.Decision tryAcquireReset(String clientIp) {
		return acquire("otp-reset-ip:" + normalizeKeyPart(clientIp), MAX_RESET_PER_IP);
	}

	private LoginRateLimiter.Decision acquire(String key, int maxAttempts) {
		Instant now = clock.instant();
		removeExpiredIfDue(now);
		Window window = windows.compute(key,
				(k, current) -> current == null || current.isOverAt(now) ? new Window(now, 1) : current.plusOne());
		if (window.attempts() <= maxAttempts) {
			return LoginRateLimiter.Decision.ALLOWED;
		}
		return new LoginRateLimiter.Decision(false, Duration.between(now, window.end()),
				window.attempts() == maxAttempts + 1);
	}

	private void removeExpiredIfDue(Instant now) {
		if (now.isBefore(nextCleanup)) {
			return;
		}
		nextCleanup = now.plus(WINDOW);
		windows.values().removeIf(w -> w.isOverAt(now));
	}

	private static String normalizeKeyPart(String raw) {
		return raw == null ? "unknown" : raw.strip();
	}

	private record Window(Instant start, int attempts) {

		Instant end() {
			return start.plus(WINDOW);
		}

		boolean isOverAt(Instant now) {
			return !now.isBefore(end());
		}

		Window plusOne() {
			return new Window(start, attempts + 1);
		}

	}

}
