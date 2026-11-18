package vn.stagepass.core.admin;

import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.media.Media;
import vn.stagepass.core.media.MediaService;
import vn.stagepass.core.moment.Moment;
import vn.stagepass.core.moment.MomentRepository;
import vn.stagepass.core.report.Report;
import vn.stagepass.core.report.ReportRepository;
import vn.stagepass.core.user.User;
import vn.stagepass.core.user.UserRepository;
import vn.stagepass.core.wallet.TopupOrder;
import vn.stagepass.core.wallet.WalletService;

/** Thao tác của admin. Mọi thao tác ghi đều được lưu vào nhật ký admin_audit trong cùng giao dịch. */
@Service
public class AdminService {
    static final int MAX_ADJUST = 100_000;

    private final UserRepository users;
    private final MomentRepository moments;
    private final ReportRepository reports;
    private final MediaService media;
    private final WalletService wallet;
    private final AdminQueries q;

    public AdminService(UserRepository users, MomentRepository moments, ReportRepository reports, MediaService media,
                        WalletService wallet, AdminQueries q) {
        this.users = users;
        this.moments = moments;
        this.reports = reports;
        this.media = media;
        this.wallet = wallet;
        this.q = q;
    }

    // ---------- người dùng ----------

    @Transactional
    public void ban(UUID adminId, UUID userId, String reason) {
        String r = required(reason, 200, "Hãy ghi lý do khóa tài khoản");
        User u = target(adminId, userId);
        if (u.getStatus() == User.Status.BANNED) throw ApiException.conflict("already_banned", "Tài khoản này đã bị khóa");
        u.setStatus(User.Status.BANNED);
        u.setBannedReason(r);
        q.audit(adminId, "user.ban", "@" + u.getUsername(), r);
    }

    @Transactional
    public void unban(UUID adminId, UUID userId) {
        User u = target(adminId, userId);
        if (u.getStatus() == User.Status.ACTIVE) throw ApiException.conflict("not_banned", "Tài khoản này đang hoạt động");
        u.setStatus(User.Status.ACTIVE);
        u.setBannedReason(null);
        q.audit(adminId, "user.unban", "@" + u.getUsername(), "");
    }

    @Transactional
    public int adjustXu(UUID adminId, UUID userId, Integer amount, String note) {
        if (amount == null || amount == 0 || Math.abs(amount) > MAX_ADJUST) {
            throw ApiException.badRequest("bad_amount", "Số Xu điều chỉnh phải khác 0 và không quá " + MAX_ADJUST);
        }
        String n = required(note, 100, "Hãy ghi lý do điều chỉnh (người dùng sẽ thấy trong lịch sử ví)");
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        int balance = wallet.adjust(userId, amount, n);
        q.audit(adminId, "wallet.adjust", "@" + u.getUsername(), (amount > 0 ? "+" : "") + amount + " Xu · " + n);
        return balance;
    }

    // ---------- báo cáo ----------

    /**
     * remove: ẩn kỷ niệm (chỉ chủ còn thấy, kèm lý do) và đóng mọi báo cáo đang chờ về kỷ niệm đó.
     * dismiss: đóng riêng báo cáo này.
     */
    @Transactional
    public void resolveReport(UUID adminId, UUID reportId, String action) {
        Report r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Không tìm thấy báo cáo"));
        if (r.getStatus() != Report.Status.PENDING) throw ApiException.conflict("already_resolved", "Báo cáo này đã được xử lý");
        switch (action == null ? "" : action) {
            case "remove" -> {
                String label = reasonLabel(r.getReason());
                if (r.getMomentId() != null) {
                    moments.findById(r.getMomentId()).ifPresent(m -> m.hide("Vi phạm: " + label));
                    for (Report other : reports.findByMomentIdAndStatus(r.getMomentId(), Report.Status.PENDING)) {
                        other.resolve(Report.Status.REMOVED, adminId);
                    }
                }
                r.resolve(Report.Status.REMOVED, adminId);
                q.audit(adminId, "report.remove", r.getTargetTitle(), label);
            }
            case "dismiss" -> {
                r.resolve(Report.Status.DISMISSED, adminId);
                q.audit(adminId, "report.dismiss", r.getTargetTitle(), reasonLabel(r.getReason()));
            }
            default -> throw ApiException.badRequest("bad_action", "Thao tác không hợp lệ");
        }
    }

    /** Mở lại báo cáo đã xử lý. Nếu trước đó đã gỡ thì hiện lại kỷ niệm. */
    @Transactional
    public void reopenReport(UUID adminId, UUID reportId) {
        Report r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Không tìm thấy báo cáo"));
        if (r.getStatus() == Report.Status.PENDING) throw ApiException.conflict("pending", "Báo cáo này đang chờ xử lý");
        if (r.getStatus() == Report.Status.REMOVED && r.getMomentId() != null) {
            moments.findById(r.getMomentId()).ifPresent(Moment::unhide);
        }
        r.resolve(Report.Status.PENDING, adminId);
        q.audit(adminId, "report.reopen", r.getTargetTitle(), "");
    }

    // ---------- giao dịch ----------

    @Transactional
    public void approveTopup(UUID adminId, String code) {
        TopupOrder o = wallet.approveManually(code == null ? "" : code.trim().toUpperCase(Locale.ROOT));
        String detail = o.getReceivedVnd() != null && o.getReceivedVnd() != o.getVnd()
                ? "Ngân hàng ghi nhận " + o.getReceivedVnd() + "đ, lệnh nạp " + o.getVnd() + "đ"
                : "Lệnh nạp " + o.getVnd() + "đ";
        q.audit(adminId, "topup.approve", o.getCode(), detail);
    }

    // ---------- tệp ----------

    @Transactional
    public void deleteMedia(UUID adminId, UUID mediaId, String reason) {
        String r = required(reason, 120, "Hãy ghi lý do xóa tệp");
        Media m = media.get(mediaId);
        User owner = users.findById(m.getOwnerId()).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        if (mediaId.equals(owner.getAvatarMediaId())) owner.setAvatarMediaId(null);
        media.deleteNow(m);
        q.audit(adminId, "media.delete", "@" + owner.getUsername() + " · " + m.getKind(), r);
    }

    // ---------- nội bộ ----------

    /** Người bị thao tác: không phải chính mình, không phải admin khác. */
    private User target(UUID adminId, UUID userId) {
        if (userId.equals(adminId)) throw ApiException.badRequest("self", "Bạn không thể thao tác trên tài khoản của chính mình");
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        if (u.getRole() == User.Role.ADMIN) throw ApiException.forbidden("Không thể khóa tài khoản quản trị khác");
        return u;
    }

    private static String required(String s, int max, String message) {
        String t = s == null ? "" : s.trim();
        if (t.isEmpty()) throw ApiException.badRequest("required", message);
        if (t.length() > max) throw ApiException.badRequest("too_long", "Tối đa " + max + " ký tự");
        return t;
    }

    static String reasonLabel(Report.Reason r) {
        return switch (r) {
            case COPYRIGHT -> "Bản quyền";
            case NSFW -> "Nội dung nhạy cảm";
            case SPAM -> "Spam / lừa đảo";
            case PRIVACY -> "Quyền riêng tư";
            case OTHER -> "Khác";
        };
    }
}
