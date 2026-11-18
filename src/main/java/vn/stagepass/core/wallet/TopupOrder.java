package vn.stagepass.core.wallet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "topup_orders")
public class TopupOrder {
    public enum Status { PENDING, PAID, EXPIRED, CANCELLED }

    /** Mã nạp, cũng là nội dung chuyển khoản để đối chiếu, ví dụ SPK7Q2MX. */
    @Id
    private String code;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "pack_id", nullable = false)
    private String packId;

    @Column(nullable = false)
    private int vnd;

    /** Xu gốc của gói (chưa gồm thưởng). */
    @Column(nullable = false)
    private int xu;

    @Column(nullable = false)
    private int bonus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** Số tiền ngân hàng báo đã nhận; khác vnd nghĩa là lệch, chờ admin xử lý. */
    @Column(name = "received_vnd")
    private Integer receivedVnd;

    protected TopupOrder() {}

    public TopupOrder(String code, UUID userId, Catalog.XuPack pack, Instant now, Instant expiresAt) {
        this.code = code;
        this.userId = userId;
        this.packId = pack.id();
        this.vnd = pack.vnd();
        this.xu = pack.xu();
        this.bonus = pack.bonus();
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    /** Trạng thái thực: đơn chờ đã quá hạn được coi là hết hạn. */
    public Status effectiveStatus(Instant now) {
        return status == Status.PENDING && expiresAt.isBefore(now) ? Status.EXPIRED : status;
    }

    public String getCode() { return code; }
    public UUID getUserId() { return userId; }
    public String getPackId() { return packId; }
    public int getVnd() { return vnd; }
    public int getXu() { return xu; }
    public int getBonus() { return bonus; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }
    public Integer getReceivedVnd() { return receivedVnd; }
    public void setReceivedVnd(Integer receivedVnd) { this.receivedVnd = receivedVnd; }
    /** Đã nhận tiền nhưng sai số tiền và chưa được cộng Xu. */
    public boolean isMismatch() { return status != Status.PAID && receivedVnd != null && receivedVnd != vnd; }
}
