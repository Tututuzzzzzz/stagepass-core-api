-- Stagepass core schema v1: người dùng, kỷ niệm, media, ví Xu (ledger), lệnh nạp.

CREATE TABLE users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(254) NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,
    username        VARCHAR(24)  NOT NULL,
    display_name    VARCHAR(40)  NOT NULL,
    bio             VARCHAR(160) NOT NULL DEFAULT '',
    avatar_media_id UUID,
    role            VARCHAR(16)  NOT NULL DEFAULT 'USER',
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    vip_until       TIMESTAMPTZ,
    prefs           JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));
CREATE UNIQUE INDEX ux_users_username ON users (username);

CREATE TABLE moments (
    id          UUID PRIMARY KEY,
    owner_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    slug        VARCHAR(80)  NOT NULL,
    type        VARCHAR(16)  NOT NULL,
    artist      VARCHAR(40)  NOT NULL,
    title       VARCHAR(80)  NOT NULL,
    event_date  DATE         NOT NULL,
    venue       VARCHAR(120) NOT NULL,
    city        VARCHAR(80)  NOT NULL,
    country     VARCHAR(80)  NOT NULL DEFAULT '',
    lat         DOUBLE PRECISION,
    lng         DOUBLE PRECISION,
    zone        VARCHAR(16),
    seat        VARCHAR(24),
    gate        VARCHAR(10),
    palette     JSONB        NOT NULL,
    lightstick  VARCHAR(24)  NOT NULL DEFAULT '',
    mood        VARCHAR(60)  NOT NULL DEFAULT '',
    diary       TEXT         NOT NULL DEFAULT '',
    setlist     JSONB        NOT NULL DEFAULT '[]'::jsonb,
    keepsakes   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    visibility  VARCHAR(16)  NOT NULL DEFAULT 'PRIVATE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ux_moments_owner_slug UNIQUE (owner_id, slug)
);
CREATE INDEX ix_moments_owner_date ON moments (owner_id, event_date DESC);

-- Ảnh / video. moment_id NULL = vừa tải lên, chưa gắn vào kỷ niệm nào (được dọn sau 24h).
CREATE TABLE media (
    id            UUID PRIMARY KEY,
    owner_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    moment_id     UUID         REFERENCES moments (id) ON DELETE CASCADE,
    kind          VARCHAR(8)   NOT NULL,
    content_type  VARCHAR(80)  NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    storage_key   VARCHAR(200) NOT NULL,
    thumb_key     VARCHAR(200),
    thumb_bytes   BIGINT       NOT NULL DEFAULT 0,
    aspect        VARCHAR(12)  NOT NULL DEFAULT 'square',
    caption       VARCHAR(80)  NOT NULL DEFAULT '',
    taken_time    VARCHAR(5),
    position      INT          NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_media_moment ON media (moment_id, position);
CREATE INDEX ix_media_owner ON media (owner_id);

ALTER TABLE users ADD CONSTRAINT fk_users_avatar FOREIGN KEY (avatar_media_id) REFERENCES media (id) ON DELETE SET NULL;

-- Ví Xu: mỗi giao dịch là một dòng bất biến; số dư = tổng amount. ref duy nhất để chống cộng trùng.
CREATE TABLE wallet_ledger (
    id          UUID PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    kind        VARCHAR(8)   NOT NULL,
    amount      INT          NOT NULL,
    note        VARCHAR(120) NOT NULL,
    ref         VARCHAR(40)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ux_ledger_ref UNIQUE (ref)
);
CREATE INDEX ix_ledger_user ON wallet_ledger (user_id, created_at);

CREATE TABLE topup_orders (
    code        VARCHAR(12)  PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    pack_id     VARCHAR(16)  NOT NULL,
    vnd         INT          NOT NULL,
    xu          INT          NOT NULL,
    bonus       INT          NOT NULL,
    status      VARCHAR(12)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ  NOT NULL,
    paid_at     TIMESTAMPTZ
);
CREATE INDEX ix_topup_user ON topup_orders (user_id, created_at DESC);
