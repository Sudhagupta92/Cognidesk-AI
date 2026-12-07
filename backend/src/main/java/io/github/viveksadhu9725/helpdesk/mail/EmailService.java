package io.github.viveksadhu9725.helpdesk.mail;

/** Sends transactional application emails (password reset links). */
public interface EmailService {

	void sendPasswordResetEmail(String toEmail, String resetUrl);

	void sendPasswordResetOtpEmail(String toEmail, String otp);

}
