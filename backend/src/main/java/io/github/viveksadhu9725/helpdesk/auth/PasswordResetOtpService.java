package io.github.viveksadhu9725.helpdesk.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.viveksadhu9725.helpdesk.auth.dto.ForgotPasswordOtpRequest;
import io.github.viveksadhu9725.helpdesk.auth.dto.MessageResponse;
import io.github.viveksadhu9725.helpdesk.auth.dto.ResetPasswordWithOtpRequest;
import io.github.viveksadhu9725.helpdesk.auth.dto.VerifyOtpRequest;
import io.github.viveksadhu9725.helpdesk.common.error.FieldViolation;
import io.github.viveksadhu9725.helpdesk.common.error.InvalidOtpException;
import io.github.viveksadhu9725.helpdesk.common.error.RateLimitedException;
import io.github.viveksadhu9725.helpdesk.common.error.RequestValidationException;
import io.github.viveksadhu9725.helpdesk.mail.EmailService;
import io.github.viveksadhu9725.helpdesk.user.EmailNormalizer;
import io.github.viveksadhu9725.helpdesk.user.PasswordPolicy;
import io.github.viveksadhu9725.helpdesk.user.User;
import io.github.viveksadhu9725.helpdesk.user.UserRepository;

/**
 * Handles email OTP-based self-service password reset with 5-minute single-use 6-digit codes,
 * brute-force attempt limits, rate limiting, anti-enumeration responses, and session revocation.
 */
@Service
public class PasswordResetOtpService {

	public static final String FORGOT_PASSWORD_RESPONSE_MESSAGE =
			"If an account with that email exists, a 6-digit verification code has been sent.";

	public static final String VERIFY_OTP_RESPONSE_MESSAGE = "Verification code confirmed.";

	public static final String RESET_PASSWORD_RESPONSE_MESSAGE = "Password has been reset successfully.";

	public static final Duration OTP_TTL = Duration.ofMinutes(5);

	public static final int MAX_FAILED_ATTEMPTS = 5;

	private static final Duration EXPIRED_RETENTION = Duration.ofDays(1);

	private static final String INVALID_OR_EXPIRED_OTP_MESSAGE = "Invalid or expired verification code.";

	private static final Logger log = LoggerFactory.getLogger(PasswordResetOtpService.class);

	private final UserRepository users;

	private final PasswordResetOtpRepository otps;

	private final RefreshTokenService refreshTokens;

	private final PasswordPolicy passwordPolicy;

	private final PasswordEncoder passwordEncoder;

	private final PasswordResetOtpRateLimiter rateLimiter;

	private final EmailService emailService;

	private final TransactionTemplate transactions;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	public PasswordResetOtpService(UserRepository users, PasswordResetOtpRepository otps,
			RefreshTokenService refreshTokens, PasswordPolicy passwordPolicy, PasswordEncoder passwordEncoder,
			PasswordResetOtpRateLimiter rateLimiter, EmailService emailService, TransactionTemplate transactions,
			Clock clock) {
		this.users = users;
		this.otps = otps;
		this.refreshTokens = refreshTokens;
		this.passwordPolicy = passwordPolicy;
		this.passwordEncoder = passwordEncoder;
		this.rateLimiter = rateLimiter;
		this.emailService = emailService;
		this.transactions = transactions;
		this.clock = clock;
	}

	public MessageResponse requestOtp(ForgotPasswordOtpRequest request, String clientIp) {
		String email = EmailNormalizer.normalize(request.email());
		LoginRateLimiter.Decision limit = rateLimiter.tryAcquireForgot(clientIp, email);
		if (!limit.allowed()) {
			if (limit.firstRejection()) {
				log.warn("Forgot-password OTP rate limit exceeded for ip={}", clientIp);
			}
			throw new RateLimitedException("Too many password reset requests. Please try again later.",
					limit.retryAfter());
		}

		IssuedOtpEmail issued = transactions.execute(status -> issueOtpIfEligible(email));
		if (issued != null) {
			emailService.sendPasswordResetOtpEmail(issued.recipientEmail(), issued.otp());
		}
		return new MessageResponse(FORGOT_PASSWORD_RESPONSE_MESSAGE);
	}

	public MessageResponse verifyOtp(VerifyOtpRequest request, String clientIp) {
		LoginRateLimiter.Decision limit = rateLimiter.tryAcquireVerify(clientIp);
		if (!limit.allowed()) {
			if (limit.firstRejection()) {
				log.warn("Verify-OTP rate limit exceeded for ip={}", clientIp);
			}
			throw new RateLimitedException("Too many verification attempts. Please try again later.",
					limit.retryAfter());
		}

		String email = EmailNormalizer.normalize(request.email());
		Boolean verified = transactions.execute(status -> verifyOtpInTransaction(email, request.otp()));
		if (!Boolean.TRUE.equals(verified)) {
			throw new InvalidOtpException(INVALID_OR_EXPIRED_OTP_MESSAGE);
		}
		return new MessageResponse(VERIFY_OTP_RESPONSE_MESSAGE);
	}

	public MessageResponse resetPasswordWithOtp(ResetPasswordWithOtpRequest request, String clientIp) {
		LoginRateLimiter.Decision limit = rateLimiter.tryAcquireReset(clientIp);
		if (!limit.allowed()) {
			if (limit.firstRejection()) {
				log.warn("Reset-password-with-OTP rate limit exceeded for ip={}", clientIp);
			}
			throw new RateLimitedException("Too many password reset attempts. Please try again later.",
					limit.retryAfter());
		}

		validatePasswordChange(request.newPassword(), request.confirmPassword());

		String email = EmailNormalizer.normalize(request.email());
		// Encode outside the DB transaction so BCrypt work never holds row locks.
		String newPasswordHash = passwordEncoder.encode(request.newPassword());

		Boolean applied = transactions.execute(status -> applyPasswordReset(email, request.otp(), newPasswordHash));
		if (!Boolean.TRUE.equals(applied)) {
			throw new InvalidOtpException(INVALID_OR_EXPIRED_OTP_MESSAGE);
		}
		return new MessageResponse(RESET_PASSWORD_RESPONSE_MESSAGE);
	}

	@Transactional
	public int deleteExpired() {
		return otps.deleteExpiredBefore(clock.instant().minus(EXPIRED_RETENTION));
	}

	private IssuedOtpEmail issueOtpIfEligible(String normalizedEmail) {
		User user = users.findByEmail(normalizedEmail).orElse(null);
		if (user == null || !user.isActive()) {
			return null;
		}
		Long userId = user.getId();
		String recipientEmail = user.getEmail();
		Instant now = clock.instant();
		String otp = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
		String otpHash = hashOtp(userId, otp);

		otps.markUnusedUsedForUser(userId, now);
		otps.save(new PasswordResetOtp(users.getReferenceById(userId), otpHash, now.plus(OTP_TTL), now));
		log.info("Issued password reset OTP for userId={}", userId);
		return new IssuedOtpEmail(recipientEmail, otp);
	}

	private boolean verifyOtpInTransaction(String normalizedEmail, String otp) {
		Instant now = clock.instant();
		User user = users.findByEmail(normalizedEmail).filter(User::isActive).orElse(null);
		if (user == null) {
			return false;
		}
		PasswordResetOtp entity = otps.findLatestUnusedByUserIdForUpdate(user.getId()).orElse(null);
		if (entity == null || entity.isUsed() || entity.isExpiredAt(now)
				|| entity.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
			return false;
		}
		if (!matchesOtp(entity.getOtpHash(), user.getId(), otp)) {
			int attempts = entity.incrementFailedAttempts();
			if (attempts >= MAX_FAILED_ATTEMPTS) {
				entity.markUsed(now);
			}
			otps.flush();
			return false;
		}
		return true;
	}

	private boolean applyPasswordReset(String normalizedEmail, String otp, String newPasswordHash) {
		Instant now = clock.instant();
		User user = users.findByEmail(normalizedEmail)
				.flatMap(found -> users.findByIdForUpdate(found.getId()))
				.filter(User::isActive)
				.orElse(null);
		if (user == null) {
			return false;
		}
		PasswordResetOtp entity = otps.findLatestUnusedByUserIdForUpdate(user.getId()).orElse(null);
		if (entity == null || entity.isUsed() || entity.isExpiredAt(now)
				|| entity.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
			return false;
		}
		if (!matchesOtp(entity.getOtpHash(), user.getId(), otp)) {
			int attempts = entity.incrementFailedAttempts();
			if (attempts >= MAX_FAILED_ATTEMPTS) {
				entity.markUsed(now);
			}
			otps.flush();
			return false;
		}

		user.changePasswordHash(newPasswordHash);
		entity.markUsed(now);
		otps.flush();
		otps.markUnusedUsedForUser(user.getId(), now);
		int revokedSessions = refreshTokens.endAllSessions(user.getId(), RevokeReason.PASSWORD_CHANGED);
		log.info("Completed OTP password reset for userId={}; revoked {} active refresh token(s)", user.getId(),
				revokedSessions);
		return true;
	}

	private void validatePasswordChange(String newPassword, String confirmPassword) {
		List<FieldViolation> errors = new ArrayList<>();
		for (String message : passwordPolicy.violations(newPassword)) {
			errors.add(new FieldViolation("newPassword", message));
		}
		if (!Objects.equals(newPassword, confirmPassword)) {
			errors.add(new FieldViolation("confirmPassword", "Passwords do not match."));
		}
		if (!errors.isEmpty()) {
			throw new RequestValidationException(errors);
		}
	}

	static String hashOtp(Long userId, String otp) {
		return RefreshTokenService.hash(userId + ":" + otp);
	}

	private static boolean matchesOtp(String storedHash, Long userId, String candidateOtp) {
		String candidateHash = hashOtp(userId, candidateOtp);
		return MessageDigest.isEqual(storedHash.getBytes(StandardCharsets.UTF_8),
				candidateHash.getBytes(StandardCharsets.UTF_8));
	}

	private record IssuedOtpEmail(String recipientEmail, String otp) {

		@Override
		public String toString() {
			return "IssuedOtpEmail[recipientEmail=" + recipientEmail + "]";
		}

	}

}
