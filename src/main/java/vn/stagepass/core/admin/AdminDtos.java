package vn.stagepass.core.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Dữ liệu trả về cho trang quản trị. */
public final class AdminDtos {
    private AdminDtos() {}

    public record PageDto<T>(List<T> items, long total, int page, int size) {}

    public record StatsDto(
            long users, long vipUsers, long bannedUsers, long newUsers7d,
            long moments, long hiddenMoments,
            long mediaCount, long mediaBytes,
            long revenueVnd, long revenue30dVnd, long paidTopups,
            long pendingReports, long mismatchTopups) {}

    public record UserRow(
            UUID id, String username, String name, String email, String avatarUrl, String role, String status,
            String bannedReason, boolean vip, Instant vipUntil, long moments, long storage, long balance, Instant createdAt) {}

    public record ReportRow(
            UUID id, String reason, String status, String note, Instant createdAt, Instant resolvedAt,
            String resolvedBy, Target target, String reporter) {
        /** username + slug để mở kỷ niệm; slug null khi kỷ niệm đã bị xóa. */
        public record Target(UUID momentId, String username, String slug, String title, Boolean hidden) {}
    }

    public record TopupRow(
            String code, String username, String packId, int vnd, int xu, Integer receivedVnd, String status,
            Instant createdAt, Instant paidAt) {}

    public record MediaRow(
            UUID id, String username, String kind, long size, Instant createdAt, String url, String thumbUrl,
            boolean avatar, MomentRef moment) {
        public record MomentRef(String slug, String title) {}
    }

    public record AuditRow(UUID id, Instant at, String admin, String action, String target, String detail) {}
}
