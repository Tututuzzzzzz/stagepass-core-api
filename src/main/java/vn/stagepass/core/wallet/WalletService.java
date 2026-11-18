package vn.stagepass.core.wallet;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.user.User;
import vn.stagepass.core.user.UserRepository;

@Service
public class WalletService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final LedgerRepository ledger;
    private final TopupRepository topups;
    private final UserRepository users;

    public WalletService(LedgerRepository ledger, TopupRepository topups, UserRepository users) {
        this.ledger = ledger;
        this.topups = topups;
        this.users = users;
    }

    // ---------- DTO ----------

    public record LedgerDto(UUID id, Instant at, String kind, int amount, String note, String ref) {
        static LedgerDto of(LedgerEntry e) {
            return new LedgerDto(e.getId(), e.getCreatedAt(), e.getKind().name().toLowerCase(Locale.ROOT), e.getAmount(), e.getNote(), e.getRef());
        }
    }

    public record OrderDto(String code, String packId, int vnd, int xu, Instant createdAt, Instant expiresAt, String status, Instant paidAt) {
        static OrderDto of(TopupOrder o) {
            return new OrderDto(o.getCode(), o.getPackId(), o.getVnd(), o.getXu() + o.getBonus(), o.getCreatedAt(), o.getExpiresAt(),
                    o.effectiveStatus(Instant.now()).name().toLowerCase(Locale.ROOT), o.getPaidAt());
        }
    }

    public record WalletDto(int balance, boolean vip, Instant vipUntil, List<LedgerDto> ledger, List<OrderDto> orders) {}

    // ---------- đọc ----------

    public int balance(UUID userId) {
        return ledger.balance(userId);
    }

    @Transactional(readOnly = true)
    public WalletDto wallet(UUID userId) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        return new WalletDto(
                ledger.balance(userId),
                u.isVip(),
                u.getVipUntil(),
                ledger.findByUserIdOrderByCreatedAtDesc(userId).stream().map(LedgerDto::of).toList(),
                topups.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 10)).stream().map(OrderDto::of).toList());
    }

    // ---------- ghi ----------

    /** Quà chào mừng khi tạo tài khoản. ref gắn với id người dùng nên chỉ cộng một lần. */
    @Transactional
    public void grantWelcome(UUID userId) {
        String ref = "WELCOME-" + userId;
        if (!ledger.existsByRef(ref)) {
            ledger.save(new LedgerEntry(userId, LedgerEntry.Kind.BONUS, Catalog.WELCOME_BONUS, "Quà chào mừng", ref));
        }
    }

    @Transactional
    public OrderDto createTopup(UUID userId, String packId) {
        Catalog.XuPack pack = Catalog.pack(packId).orElseThrow(() -> ApiException.badRequest("unknown_pack", "Gói nạp không tồn tại"));
        Instant now = Instant.now();
        String code;
        do {
            code = newCode();
        } while (topups.existsById(code));
        TopupOrder o = new TopupOrder(code, userId, pack, now, now.plus(Catalog.TOPUP_TTL_MIN, ChronoUnit.MINUTES));
        return OrderDto.of(topups.save(o));
    }

    @Transactional
    public OrderDto cancelTopup(UUID userId, String code) {
        TopupOrder o = topups.findForUpdate(code).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy lệnh nạp"));
        if (o.effectiveStatus(Instant.now()) == TopupOrder.Status.PENDING) o.setStatus(TopupOrder.Status.CANCELLED);
        return OrderDto.of(o);
    }

    /**
     * Ngân hàng / cổng thanh toán báo đã nhận tiền cho mã nạp. Idempotent: cùng một mã gọi bao nhiêu lần
     * cũng chỉ cộng Xu một lần (khóa dòng đơn + ref duy nhất trong sổ).
     * Tiền về sau khi mã hết hạn hoặc bị hủy vẫn được cộng — người dùng đã chuyển khoản thật.
     * Sai số tiền: ghi lại số tiền thực nhận (không hoàn tác khi báo lỗi) để admin đối soát rồi xác nhận tay.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public OrderDto confirmPayment(String code, int amountVnd) {
        TopupOrder o = topups.findForUpdate(code).orElseThrow(() -> ApiException.notFound("Không tìm thấy lệnh nạp"));
        if (o.getStatus() == TopupOrder.Status.PAID) return OrderDto.of(o);
        o.setReceivedVnd(amountVnd);
        if (amountVnd != o.getVnd()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "amount_mismatch",
                    "Số tiền nhận được (" + amountVnd + "đ) khác số tiền của lệnh nạp (" + o.getVnd() + "đ), cần kiểm tra tay");
        }
        credit(o, "qua VietQR");
        return OrderDto.of(o);
    }

    /**
     * Admin xác nhận tay một lệnh nạp (sau khi kiểm tra sao kê ngân hàng): cộng đúng số Xu của gói.
     * Dùng chung ref với webhook nên không thể cộng hai lần.
     */
    @Transactional
    public TopupOrder approveManually(String code) {
        TopupOrder o = topups.findForUpdate(code).orElseThrow(() -> ApiException.notFound("Không tìm thấy lệnh nạp"));
        if (o.getStatus() == TopupOrder.Status.PAID) throw ApiException.conflict("already_paid", "Lệnh nạp này đã được cộng Xu");
        credit(o, "(admin xác nhận)");
        return o;
    }

    /** Admin cộng / trừ Xu kèm lý do. Không trừ quá số dư hiện có. */
    @Transactional
    public int adjust(UUID userId, int amount, String note) {
        users.findForUpdate(userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        int balance = ledger.balance(userId);
        if (balance + amount < 0) throw ApiException.badRequest("insufficient_xu", "Người dùng chỉ còn " + balance + " Xu");
        ledger.save(new LedgerEntry(userId, LedgerEntry.Kind.ADJUST, amount, note, "ADJ-" + UUID.randomUUID()));
        return balance + amount;
    }

    private void credit(TopupOrder o, String via) {
        o.setStatus(TopupOrder.Status.PAID);
        o.setPaidAt(Instant.now());
        String code = o.getCode();
        if (!ledger.existsByRef(code)) {
            ledger.save(new LedgerEntry(o.getUserId(), LedgerEntry.Kind.TOPUP, o.getXu(),
                    "Nạp " + String.format(Locale.forLanguageTag("vi-VN"), "%,d", o.getVnd()).replace(',', '.') + "đ " + via, code));
            if (o.getBonus() > 0) {
                ledger.save(new LedgerEntry(o.getUserId(), LedgerEntry.Kind.BONUS, o.getBonus(), "Thưởng gói nạp", code + "-BONUS"));
            }
        }
    }

    /** Giả lập ngân hàng báo có cho đơn của chính mình (chỉ dùng khi phát triển). */
    @Transactional
    public OrderDto simulatePaid(UUID userId, String code) {
        TopupOrder o = topups.findById(code).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy lệnh nạp"));
        return confirmPayment(code, o.getVnd());
    }

    /** Mở / gia hạn VIP bằng Xu. Gia hạn khi còn hạn thì cộng nối tiếp vào ngày hết hạn. */
    @Transactional
    public WalletDto buyVip(UUID userId, String planId) {
        Catalog.VipPlan plan = Catalog.plan(planId).orElseThrow(() -> ApiException.badRequest("unknown_plan", "Gói VIP không tồn tại"));
        User u = users.findForUpdate(userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        int balance = ledger.balance(userId);
        if (balance < plan.xu()) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "insufficient_xu",
                    "Không đủ Xu, bạn cần thêm " + (plan.xu() - balance) + " Xu");
        }
        Instant now = Instant.now();
        Instant from = u.isVip() ? u.getVipUntil() : now;
        u.setVipUntil(from.plus(plan.days(), ChronoUnit.DAYS));
        ledger.save(new LedgerEntry(userId, LedgerEntry.Kind.SPEND, -plan.xu(), "Mở VIP " + plan.label(), "VIP-" + UUID.randomUUID()));
        return wallet(userId);
    }

    private static String newCode() {
        StringBuilder sb = new StringBuilder("SP");
        for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }
}
