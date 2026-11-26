-- Quên mật khẩu (link đặt lại gửi qua email) và đăng nhập bằng Google.

-- Tài khoản tạo bằng Google có thể chưa có mật khẩu.
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- Mã tài khoản Google ("sub" trong ID token), gắn khi đăng nhập bằng Google lần đầu.
ALTER TABLE users ADD COLUMN google_sub VARCHAR(64);
CREATE UNIQUE INDEX ux_users_google_sub ON users (google_sub) WHERE google_sub IS NOT NULL;

-- Đổi / đặt lại mật khẩu: phiên đăng nhập cấp trước thời điểm này hết hiệu lực.
ALTER TABLE users ADD COLUMN credentials_changed_at TIMESTAMPTZ;

-- Chỉ lưu băm SHA-256 của mã trong link, không lưu mã gốc.
CREATE TABLE password_resets (
    id          UUID PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ  NOT NULL,
    used_at     TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_password_resets_token ON password_resets (token_hash);
CREATE INDEX ix_password_resets_user ON password_resets (user_id, created_at);
