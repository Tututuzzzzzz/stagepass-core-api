package vn.stagepass.core.wallet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Một dòng trong sổ Xu. Không bao giờ sửa hay xóa — muốn hoàn tác thì ghi thêm dòng âm. */
@Entity
@Immutable
@Table(name = "wallet_ledger")
public class LedgerEntry {
    /** ADJUST: admin điều chỉnh tay (bồi hoàn, thu hồi), luôn kèm ghi chú. */
    public enum Kind { TOPUP, BONUS, SPEND, ADJUST }

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Column(nullable = false)
    private int amount;

    @Column(nullable = false)
    private String note;

    /** Mã tham chiếu duy nhất toàn hệ thống — khóa chống cộng/trừ trùng. */
    @Column(nullable = false)
    private String ref;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {}

    public LedgerEntry(UUID userId, Kind kind, int amount, String note, String ref) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.kind = kind;
        this.amount = amount;
        this.note = note;
        this.ref = ref;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public Kind getKind() { return kind; }
    public int getAmount() { return amount; }
    public String getNote() { return note; }
    public String getRef() { return ref; }
    public Instant getCreatedAt() { return createdAt; }
}
