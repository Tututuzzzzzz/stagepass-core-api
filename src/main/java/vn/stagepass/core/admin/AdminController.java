package vn.stagepass.core.admin;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.stagepass.core.admin.AdminDtos.AuditRow;
import vn.stagepass.core.admin.AdminDtos.MediaRow;
import vn.stagepass.core.admin.AdminDtos.PageDto;
import vn.stagepass.core.admin.AdminDtos.ReportRow;
import vn.stagepass.core.admin.AdminDtos.StatsDto;
import vn.stagepass.core.admin.AdminDtos.TopupRow;
import vn.stagepass.core.admin.AdminDtos.UserRow;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.security.CurrentUser;

/** API quản trị. SecurityConfig chỉ cho tài khoản có vai trò ADMIN (đọc từ cơ sở dữ liệu mỗi request). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private static final int MAX_SIZE = 100;

    private final AdminQueries q;
    private final AdminService admin;

    public AdminController(AdminQueries q, AdminService admin) {
        this.q = q;
        this.admin = admin;
    }

    public record ReasonRequest(String reason) {}

    public record AdjustRequest(Integer amount, String note) {}

    public record ResolveRequest(String action) {}

    // ---------- đọc ----------

    @GetMapping("/stats")
    public StatsDto stats() {
        return q.stats();
    }

    @GetMapping("/users")
    public PageDto<UserRow> users(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(required = false) String status,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "50") int size) {
        String st = status == null || status.isBlank() ? null : oneOf(status, List.of("active", "banned")).toUpperCase(Locale.ROOT);
        return this.q.users(q, st, Math.max(page, 0), clamp(size));
    }

    @GetMapping("/reports")
    public PageDto<ReportRow> reports(@RequestParam(defaultValue = "pending") String status,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "50") int size) {
        return q.reports("done".equals(oneOf(status, List.of("pending", "done"))), Math.max(page, 0), clamp(size));
    }

    @GetMapping("/topups")
    public PageDto<TopupRow> topups(@RequestParam(defaultValue = "all") String status,
                                    @RequestParam(defaultValue = "") String q,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "50") int size) {
        return this.q.topups(oneOf(status, List.of("all", "paid", "pending", "mismatch")), q, Math.max(page, 0), clamp(size));
    }

    @GetMapping("/media")
    public PageDto<MediaRow> media(@RequestParam(required = false) String kind,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "60") int size) {
        String k = kind == null || kind.isBlank() ? null : oneOf(kind, List.of("photo", "video"));
        return q.media(k, Math.max(page, 0), clamp(size));
    }

    @GetMapping("/audit")
    public List<AuditRow> audit(@RequestParam(defaultValue = "30") int limit) {
        return q.auditLog(clamp(limit));
    }

    // ---------- thao tác ----------

    @PostMapping("/users/{id}/ban")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ban(@PathVariable UUID id, @RequestBody(required = false) ReasonRequest req) {
        admin.ban(CurrentUser.require(), id, req == null ? null : req.reason());
    }

    @PostMapping("/users/{id}/unban")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unban(@PathVariable UUID id) {
        admin.unban(CurrentUser.require(), id);
    }

    @PostMapping("/users/{id}/xu")
    public Map<String, Integer> adjust(@PathVariable UUID id, @RequestBody AdjustRequest req) {
        return Map.of("balance", admin.adjustXu(CurrentUser.require(), id, req.amount(), req.note()));
    }

    @PostMapping("/reports/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resolve(@PathVariable UUID id, @RequestBody ResolveRequest req) {
        admin.resolveReport(CurrentUser.require(), id, req.action());
    }

    @PostMapping("/reports/{id}/reopen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reopen(@PathVariable UUID id) {
        admin.reopenReport(CurrentUser.require(), id);
    }

    @PostMapping("/topups/{code}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void approve(@PathVariable String code) {
        admin.approveTopup(CurrentUser.require(), code);
    }

    @DeleteMapping("/media/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMedia(@PathVariable UUID id, @RequestBody(required = false) ReasonRequest req) {
        admin.deleteMedia(CurrentUser.require(), id, req == null ? null : req.reason());
    }

    // ---------- tiện ích ----------

    private static String oneOf(String v, List<String> allowed) {
        if (!allowed.contains(v)) throw ApiException.badRequest("bad_filter", "Bộ lọc không hợp lệ");
        return v;
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), MAX_SIZE);
    }
}
