package io.github.viveksadhu9725.helpdesk.auth;

import java.time.Instant;
import java.util.Objects;

import io.github.viveksadhu9725.helpdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Single-use, 5-minute 6-digit password reset OTP ({@code password_reset_otps}). */
@Entity
@Table(name = "password_reset_otps")
public class PasswordResetOtp {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	@Column(name = "otp_hash", nullable = false, length = 64, updatable = false)
	private String otpHash;

	@Column(name = "failed_attempts", nullable = false)
	private int failedAttempts;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected PasswordResetOtp() {
	}

	public PasswordResetOtp(User user, String otpHash, Instant expiresAt, Instant createdAt) {
		this.user = Objects.requireNonNull(user, "user must not be null");
		this.otpHash = Objects.requireNonNull(otpHash, "otpHash must not be null");
		this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
	}

	public Long getId() {
		return id;
	}

	public User getUser() {
		return user;
	}

	public String getOtpHash() {
		return otpHash;
	}

	public int getFailedAttempts() {
		return failedAttempts;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getUsedAt() {
		return usedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public boolean isUsed() {
		return usedAt != null;
	}

	public boolean isExpiredAt(Instant now) {
		return !now.isBefore(expiresAt);
	}

	public int incrementFailedAttempts() {
		this.failedAttempts += 1;
		return this.failedAttempts;
	}

	public void markUsed(Instant at) {
		this.usedAt = Objects.requireNonNull(at, "at must not be null");
	}

	@Override
	public String toString() {
		return "PasswordResetOtp[id=" + id + ", failedAttempts=" + failedAttempts + ", expiresAt=" + expiresAt
				+ ", usedAt=" + usedAt + "]";
	}

}
