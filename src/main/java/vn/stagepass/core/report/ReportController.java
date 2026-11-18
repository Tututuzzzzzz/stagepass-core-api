package vn.stagepass.core.report;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.moment.Moment;
import vn.stagepass.core.moment.MomentRepository;
import vn.stagepass.core.moment.Visibility;
import vn.stagepass.core.security.CurrentUser;
import vn.stagepass.core.user.User;
import vn.stagepass.core.user.UserRepository;

/** Người dùng đã đăng nhập báo cáo một kỷ niệm của người khác mà họ xem được. */
@RestController
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    public record ReportRequest(UUID momentId, String reason, String note) {}

    @PostMapping("/api/v1/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody ReportRequest req) {
        Report r = reports.create(CurrentUser.require(), req);
        return Map.of("id", r.getId(), "status", "pending");
    }

    @Service
    public static class ReportService {
        private final ReportRepository repo;
        private final MomentRepository moments;
        private final UserRepository users;

        public ReportService(ReportRepository repo, MomentRepository moments, UserRepository users) {
            this.repo = repo;
            this.moments = moments;
            this.users = users;
        }

        @Transactional
        public Report create(UUID reporterId, ReportRequest req) {
            if (req.momentId() == null) throw ApiException.badRequest("invalid", "Thiếu kỷ niệm cần báo cáo");
            Report.Reason reason;
            try {
                reason = Report.Reason.valueOf(String.valueOf(req.reason()).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("bad_reason", "Hãy chọn lý do báo cáo");
            }
            String note = req.note() == null ? "" : req.note().trim();
            if (note.length() > 500) throw ApiException.badRequest("bad_note", "Mô tả tối đa 500 ký tự");
            if (reason == Report.Reason.OTHER && note.isEmpty()) throw ApiException.badRequest("bad_note", "Hãy mô tả ngắn vấn đề bạn gặp");

            // Chỉ báo cáo được kỷ niệm mà mình xem được; không thấy thì trả 404 như khi xem.
            Moment m = moments.findById(req.momentId())
                    .filter(x -> x.getVisibility() != Visibility.PRIVATE && x.getHiddenAt() == null)
                    .filter(x -> users.findById(x.getOwnerId()).map(u -> u.getStatus() == User.Status.ACTIVE).orElse(false))
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy kỷ niệm"));
            if (m.getOwnerId().equals(reporterId)) throw ApiException.badRequest("own_moment", "Bạn không thể báo cáo kỷ niệm của chính mình");
            if (repo.existsByMomentIdAndReporterIdAndStatus(m.getId(), reporterId, Report.Status.PENDING)) {
                throw ApiException.conflict("already_reported", "Bạn đã báo cáo kỷ niệm này, đội ngũ đang xem xét");
            }
            String title = m.getArtist() + " — " + m.getTitle();
            return repo.save(new Report(m.getId(), m.getOwnerId(), title.length() > 120 ? title.substring(0, 120) : title, reporterId, reason, note));
        }
    }
}
