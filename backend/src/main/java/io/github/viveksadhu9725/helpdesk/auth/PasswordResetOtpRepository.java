package io.github.viveksadhu9725.helpdesk.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from PasswordResetOtp o where o.user.id = :userId and o.usedAt is null order by o.createdAt desc limit 1")
	Optional<PasswordResetOtp> findLatestUnusedByUserIdForUpdate(Long userId);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update PasswordResetOtp o set o.usedAt = :now where o.user.id = :userId and o.usedAt is null")
	int markUnusedUsedForUser(Long userId, Instant now);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from PasswordResetOtp o where o.expiresAt < :cutoff")
	int deleteExpiredBefore(Instant cutoff);

}
