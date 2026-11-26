package vn.stagepass.core.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, UUID> {
    Optional<PasswordReset> findByTokenHash(String tokenHash);

    long countByUserIdAndCreatedAtAfter(UUID userId, Instant after);

    /** Dùng một link thì mọi link khác còn hạn của tài khoản đó cũng hết hiệu lực. */
    @Modifying
    @Query("update PasswordReset r set r.usedAt = ?2 where r.userId = ?1 and r.usedAt is null")
    void useAll(UUID userId, Instant now);
}
