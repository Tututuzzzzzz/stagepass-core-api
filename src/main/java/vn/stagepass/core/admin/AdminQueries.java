package vn.stagepass.core.admin;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.stagepass.core.admin.AdminDtos.AuditRow;
import vn.stagepass.core.admin.AdminDtos.MediaRow;
import vn.stagepass.core.admin.AdminDtos.PageDto;
import vn.stagepass.core.admin.AdminDtos.ReportRow;
import vn.stagepass.core.admin.AdminDtos.StatsDto;
import vn.stagepass.core.admin.AdminDtos.TopupRow;
import vn.stagepass.core.admin.AdminDtos.UserRow;

/** Truy vấn đọc cho trang quản trị (gộp nhiều bảng), viết bằng SQL cho gọn và đủ nhanh. */
@Repository
class AdminQueries {
    /** Mọi ô tìm kiếm dùng ILIKE với ký tự thoát là dấu chấm than (tránh rắc rối thoát dấu \ trong SQL). */
    private static final String ESC = " escape '!'";

    private final NamedParameterJdbcTemplate jdbc;

    AdminQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    StatsDto stats() {
        return jdbc.queryForObject("""
                select
                  (select count(*) from users) users,
                  (select count(*) from users where vip_until > now()) vip_users,
                  (select count(*) from users where status = 'BANNED') banned_users,
                  (select count(*) from users where created_at > now() - interval '7 days') new_users,
                  (select count(*) from moments) moments,
                  (select count(*) from moments where hidden_at is not null) hidden_moments,
                  (select count(*) from media) media_count,
                  (select coalesce(sum(size_bytes + thumb_bytes), 0) from media) media_bytes,
                  (select coalesce(sum(vnd), 0) from topup_orders where status = 'PAID') revenue,
                  (select coalesce(sum(vnd), 0) from topup_orders where status = 'PAID' and paid_at > now() - interval '30 days') revenue30,
                  (select count(*) from topup_orders where status = 'PAID') paid,
                  (select count(*) from reports where status = 'PENDING') pending_reports,
                  (select count(*) from topup_orders where status <> 'PAID' and received_vnd is not null and received_vnd <> vnd) mismatch
                """, new MapSqlParameterSource(), (rs, i) -> new StatsDto(
                rs.getLong("users"), rs.getLong("vip_users"), rs.getLong("banned_users"), rs.getLong("new_users"),
                rs.getLong("moments"), rs.getLong("hidden_moments"), rs.getLong("media_count"), rs.getLong("media_bytes"),
                rs.getLong("revenue"), rs.getLong("revenue30"), rs.getLong("paid"),
                rs.getLong("pending_reports"), rs.getLong("mismatch")));
    }

    // ---------- người dùng ----------

    PageDto<UserRow> users(String q, String status, int page, int size) {
        var p = search(q).addValue("status", status).addValue("size", size).addValue("off", page * size);
        String where = " where (:q = '' or u.username ilike :like" + ESC + " or u.display_name ilike :like" + ESC
                + " or u.email ilike :like" + ESC + ") and (cast(:status as varchar) is null or u.status = :status)";
        long total = jdbc.queryForObject("select count(*) from users u" + where, p, Long.class);
        List<UserRow> items = jdbc.query("""
                select u.id, u.username, u.display_name, u.email, u.avatar_media_id, u.role, u.status, u.banned_reason,
                       u.vip_until, u.created_at,
                       (select count(*) from moments m where m.owner_id = u.id) moments,
                       (select coalesce(sum(x.size_bytes + x.thumb_bytes), 0) from media x where x.owner_id = u.id) storage,
                       (select coalesce(sum(l.amount), 0) from wallet_ledger l where l.user_id = u.id) balance
                  from users u""" + where + " order by u.created_at desc limit :size offset :off", p, (rs, i) -> {
            Instant vipUntil = instant(rs, "vip_until");
            UUID avatar = rs.getObject("avatar_media_id", UUID.class);
            return new UserRow(rs.getObject("id", UUID.class), rs.getString("username"), rs.getString("display_name"),
                    rs.getString("email"), avatar == null ? null : vn.stagepass.core.media.MediaLinks.file(avatar),
                    lower(rs.getString("role")), lower(rs.getString("status")), rs.getString("banned_reason"),
                    vipUntil != null && vipUntil.isAfter(Instant.now()), vipUntil,
                    rs.getLong("moments"), rs.getLong("storage"), rs.getLong("balance"), instant(rs, "created_at"));
        });
        return new PageDto<>(items, total, page, size);
    }

    // ---------- báo cáo ----------

    /** done=false: đang chờ (cũ nhất trước, xử lý lần lượt); done=true: đã xử lý (mới nhất trước). */
    PageDto<ReportRow> reports(boolean done, int page, int size) {
        var p = new MapSqlParameterSource().addValue("size", size).addValue("off", page * size);
        String where = done ? " where r.status <> 'PENDING'" : " where r.status = 'PENDING'";
        long total = jdbc.queryForObject("select count(*) from reports r" + where, p, Long.class);
        List<ReportRow> items = jdbc.query("""
                select r.id, r.reason, r.status, r.note, r.created_at, r.resolved_at, r.moment_id, r.target_title,
                       t.username target_username, m.slug, m.hidden_at, rep.username reporter, adm.username resolved_by
                  from reports r
                  join users t on t.id = r.target_user_id
                  left join moments m on m.id = r.moment_id
                  left join users rep on rep.id = r.reporter_id
                  left join users adm on adm.id = r.resolved_by""" + where
                + (done ? " order by r.resolved_at desc" : " order by r.created_at asc") + " limit :size offset :off", p, (rs, i) -> {
            String slug = rs.getString("slug");
            return new ReportRow(rs.getObject("id", UUID.class), lower(rs.getString("reason")), lower(rs.getString("status")),
                    rs.getString("note"), instant(rs, "created_at"), instant(rs, "resolved_at"), rs.getString("resolved_by"),
                    new ReportRow.Target(rs.getObject("moment_id", UUID.class), rs.getString("target_username"), slug,
                            rs.getString("target_title"), slug == null ? null : rs.getTimestamp("hidden_at") != null),
                    rs.getString("reporter"));
        });
        return new PageDto<>(items, total, page, size);
    }

    // ---------- giao dịch nạp ----------

    PageDto<TopupRow> topups(String filter, String q, int page, int size) {
        String cond = switch (filter == null ? "all" : filter) {
            case "paid" -> "o.status = 'PAID'";
            case "mismatch" -> "o.status <> 'PAID' and o.received_vnd is not null and o.received_vnd <> o.vnd";
            case "pending" -> "o.status = 'PENDING' and o.expires_at > now() and o.received_vnd is null";
            default -> "true";
        };
        var p = search(q).addValue("size", size).addValue("off", page * size);
        String from = " from topup_orders o join users u on u.id = o.user_id";
        String where = " where " + cond + " and (:q = '' or o.code ilike :like" + ESC + " or u.username ilike :like" + ESC + ")";
        long total = jdbc.queryForObject("select count(*)" + from + where, p, Long.class);
        Instant now = Instant.now();
        List<TopupRow> items = jdbc.query("select o.*, u.username" + from + where + " order by o.created_at desc limit :size offset :off", p, (rs, i) -> {
            String st = rs.getString("status");
            int vnd = rs.getInt("vnd");
            Integer received = (Integer) rs.getObject("received_vnd");
            String status;
            if ("PAID".equals(st)) status = "paid";
            else if (received != null && received != vnd) status = "mismatch";
            else if ("PENDING".equals(st) && instant(rs, "expires_at").isBefore(now)) status = "expired";
            else status = lower(st);
            return new TopupRow(rs.getString("code"), rs.getString("username"), rs.getString("pack_id"), vnd,
                    rs.getInt("xu") + rs.getInt("bonus"), received, status, instant(rs, "created_at"), instant(rs, "paid_at"));
        });
        return new PageDto<>(items, total, page, size);
    }

    // ---------- tệp ----------

    PageDto<MediaRow> media(String kind, int page, int size) {
        var p = new MapSqlParameterSource().addValue("size", size).addValue("off", page * size).addValue("kind", kind);
        String where = " where (cast(:kind as varchar) is null or x.kind = :kind)";
        long total = jdbc.queryForObject("select count(*) from media x" + where, p, Long.class);
        List<MediaRow> items = jdbc.query("""
                select x.id, x.kind, x.size_bytes + x.thumb_bytes size, x.created_at, x.thumb_key, u.username,
                       coalesce(u.avatar_media_id = x.id, false) is_avatar, m.slug, m.artist, m.title
                  from media x
                  join users u on u.id = x.owner_id
                  left join moments m on m.id = x.moment_id""" + where + " order by x.created_at desc limit :size offset :off", p, (rs, i) -> {
            String base = vn.stagepass.core.media.MediaLinks.of(rs.getObject("id", UUID.class));
            String slug = rs.getString("slug");
            return new MediaRow(rs.getObject("id", UUID.class), rs.getString("username"), rs.getString("kind"), rs.getLong("size"),
                    instant(rs, "created_at"), base + "/file", rs.getString("thumb_key") != null ? base + "/thumb" : base + "/file",
                    rs.getBoolean("is_avatar"),
                    slug == null ? null : new MediaRow.MomentRef(slug, rs.getString("artist") + " — " + rs.getString("title")));
        });
        return new PageDto<>(items, total, page, size);
    }

    // ---------- nhật ký ----------

    void audit(UUID adminId, String action, String target, String detail) {
        jdbc.update("insert into admin_audit (id, admin_id, action, target, detail) values (:id, :admin, :action, :target, :detail)",
                new MapSqlParameterSource().addValue("id", UUID.randomUUID()).addValue("admin", adminId).addValue("action", action)
                        .addValue("target", cut(target, 120)).addValue("detail", cut(detail == null ? "" : detail, 300)));
    }

    List<AuditRow> auditLog(int limit) {
        return jdbc.query("""
                select a.id, a.created_at, u.username, a.action, a.target, a.detail
                  from admin_audit a left join users u on u.id = a.admin_id
                 order by a.created_at desc limit :limit""", new MapSqlParameterSource("limit", limit), (rs, i) ->
                new AuditRow(rs.getObject("id", UUID.class), instant(rs, "created_at"), rs.getString("username"),
                        rs.getString("action"), rs.getString("target"), rs.getString("detail")));
    }

    // ---------- tiện ích ----------

    /** :q (đã cắt khoảng trắng) và :like = "chứa q", thoát % _ ! để người tìm gõ ký tự đó không khớp tất cả. */
    private static MapSqlParameterSource search(String q) {
        String t = q == null ? "" : q.trim();
        String like = "%" + t.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return new MapSqlParameterSource().addValue("q", t).addValue("like", like);
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
