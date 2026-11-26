package vn.stagepass.core.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "users")
public class User {
    public enum Role { USER, ADMIN }
    public enum Status { ACTIVE, BANNED }

    @Id
    private UUID id;

    @Column(nullable = false)
    private String email;

    /** null: tài khoản tạo bằng Google, chưa đặt mật khẩu. */
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "google_sub")
    private String googleSub;

    /** Lần đổi / đặt lại mật khẩu gần nhất; phiên cấp trước đó hết hiệu lực. */
    @Column(name = "credentials_changed_at")
    private Instant credentialsChangedAt;

    @Column(nullable = false)
    private String username;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String bio = "";

    @Column(name = "avatar_media_id")
    private UUID avatarMediaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "banned_reason")
    private String bannedReason;

    @Column(name = "vip_until")
    private Instant vipUntil;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Prefs prefs = Prefs.DEFAULT;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected User() {}

    public User(String email, String passwordHash, String username, String displayName) {
        this.id = UUID.randomUUID();
        this.email = email;
        this.passwordHash = passwordHash;
        this.username = username;
        this.displayName = displayName;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public boolean isVip() {
        return vipUntil != null && vipUntil.isAfter(Instant.now());
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public boolean hasPassword() { return passwordHash != null; }
    public String getGoogleSub() { return googleSub; }
    public void setGoogleSub(String googleSub) { this.googleSub = googleSub; }
    public Instant getCredentialsChangedAt() { return credentialsChangedAt; }

    /** Đặt mật khẩu mới và đăng xuất mọi phiên cũ. */
    public void changeCredentials(String newHash) {
        this.passwordHash = newHash;
        this.credentialsChangedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public UUID getAvatarMediaId() { return avatarMediaId; }
    public void setAvatarMediaId(UUID avatarMediaId) { this.avatarMediaId = avatarMediaId; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getBannedReason() { return bannedReason; }
    public void setBannedReason(String bannedReason) { this.bannedReason = bannedReason; }
    public Instant getVipUntil() { return vipUntil; }
    public void setVipUntil(Instant vipUntil) { this.vipUntil = vipUntil; }
    public Prefs getPrefs() { return prefs; }
    public void setPrefs(Prefs prefs) { this.prefs = prefs; }
    public Instant getCreatedAt() { return createdAt; }
}
