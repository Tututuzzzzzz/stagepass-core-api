package vn.stagepass.core.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Báo cáo một kỷ niệm vi phạm. Giữ bản chụp tiêu đề để admin vẫn đọc được khi kỷ niệm đã bị xóa. */
@Entity
@Table(name = "reports")
public class Report {
    public enum Reason { COPYRIGHT, NSFW, SPAM, PRIVACY, OTHER }
    public enum Status { PENDING, REMOVED, DISMISSED }

    @Id
    private UUID id;

    @Column(name = "moment_id")
    private UUID momentId;

    @Column(name = "target_user_id", nullable = false)
    private UUID targetUserId;

    @Column(name = "target_title", nullable = false)
    private String targetTitle;

    @Column(name = "reporter_id")
    private UUID reporterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Reason reason;

    @Column(nullable = false)
    private String note = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    protected Report() {}

    public Report(UUID momentId, UUID targetUserId, String targetTitle, UUID reporterId, Reason reason, String note) {
        this.id = UUID.randomUUID();
        this.momentId = momentId;
        this.targetUserId = targetUserId;
        this.targetTitle = targetTitle;
        this.reporterId = reporterId;
        this.reason = reason;
        this.note = note;
    }

    public void resolve(Status status, UUID adminId) {
        this.status = status;
        this.resolvedAt = status == Status.PENDING ? null : Instant.now();
        this.resolvedBy = status == Status.PENDING ? null : adminId;
    }

    public UUID getId() { return id; }
    public UUID getMomentId() { return momentId; }
    public UUID getTargetUserId() { return targetUserId; }
    public String getTargetTitle() { return targetTitle; }
    public UUID getReporterId() { return reporterId; }
    public Reason getReason() { return reason; }
    public String getNote() { return note; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
