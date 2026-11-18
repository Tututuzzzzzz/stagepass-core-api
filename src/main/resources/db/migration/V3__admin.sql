-- Quản trị: khóa tài khoản kèm lý do, ẩn kỷ niệm vi phạm, báo cáo nội dung, đối soát nạp Xu, nhật ký thao tác admin.

ALTER TABLE users ADD COLUMN banned_reason VARCHAR(200);

-- Kỷ niệm bị admin ẩn: người khác không xem được, chủ vẫn thấy kèm lý do.
ALTER TABLE moments ADD COLUMN hidden_at TIMESTAMPTZ;
ALTER TABLE moments ADD COLUMN hidden_reason VARCHAR(120);

-- Số tiền ngân hàng thực nhận (webhook). Khác số tiền lệnh nạp = lệch, chờ admin kiểm tra.
ALTER TABLE topup_orders ADD COLUMN received_vnd INT;

CREATE TABLE reports (
    id              UUID PRIMARY KEY,
    moment_id       UUID          REFERENCES moments (id) ON DELETE SET NULL,
    target_user_id  UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    target_title    VARCHAR(120)  NOT NULL,
    reporter_id     UUID          REFERENCES users (id) ON DELETE SET NULL,
    reason          VARCHAR(16)   NOT NULL,
    note            VARCHAR(500)  NOT NULL DEFAULT '',
    status          VARCHAR(12)   NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    resolved_at     TIMESTAMPTZ,
    resolved_by     UUID          REFERENCES users (id) ON DELETE SET NULL
);
CREATE INDEX ix_reports_status ON reports (status, created_at DESC);
-- Một người chỉ có một báo cáo đang chờ cho mỗi kỷ niệm.
CREATE UNIQUE INDEX ux_reports_pending ON reports (moment_id, reporter_id) WHERE status = 'PENDING';

CREATE TABLE admin_audit (
    id          UUID PRIMARY KEY,
    admin_id    UUID          REFERENCES users (id) ON DELETE SET NULL,
    action      VARCHAR(32)   NOT NULL,
    target      VARCHAR(120)  NOT NULL,
    detail      VARCHAR(300)  NOT NULL DEFAULT '',
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_at ON admin_audit (created_at DESC);
