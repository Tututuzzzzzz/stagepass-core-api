package vn.stagepass.core.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {
    @Query("select u from User u where lower(u.email) = lower(?1)")
    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByUsername(String username);

    /** Khóa dòng người dùng khi trừ Xu, để hai lần mua cùng lúc không tiêu quá số dư. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = ?1")
    Optional<User> findForUpdate(UUID id);

    boolean existsByUsername(String username);

    Optional<User> findByGoogleSub(String googleSub);

    /**
     * Vai trò của phiên đăng nhập: tài khoản còn hoạt động và phiên được cấp sau lần đổi mật khẩu gần nhất.
     * Rỗng nếu tài khoản bị khóa / xóa hoặc phiên đã bị thu hồi.
     */
    @Query("""
            select u.role from User u where u.id = ?1 and u.status = vn.stagepass.core.user.User.Status.ACTIVE
              and (u.credentialsChangedAt is null or u.credentialsChangedAt <= ?2)""")
    Optional<User.Role> sessionRole(UUID id, java.time.Instant issuedAt);

    /** Vai trò hiện tại của tài khoản còn hoạt động (rỗng nếu đã bị khóa / xóa). Đọc mỗi request để khóa có hiệu lực ngay. */
    @Query("select u.role from User u where u.id = ?1 and u.status = vn.stagepass.core.user.User.Status.ACTIVE")
    Optional<User.Role> activeRole(UUID id);

    @Query("select u from User u where lower(u.email) in ?1 and u.role <> vn.stagepass.core.user.User.Role.ADMIN")
    java.util.List<User> findToPromote(java.util.Collection<String> emails);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(?1)")
    boolean existsByEmailIgnoreCase(String email);
}
