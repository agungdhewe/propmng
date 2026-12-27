-- =============================================================================
-- V1__init_schema.sql
-- Fondasi awal skema database Property Management (propmng):
-- Multi-Entity, RBAC, Mata Uang & Kurs, Pengingat, Notifikasi, API Client, Audit Trail
-- =============================================================================

-- 1. Mata Uang (ISO 4217) — dibuat lebih dulu karena direferensikan oleh company_entity
CREATE TABLE currency (
    code           VARCHAR(3)  PRIMARY KEY,
    name           VARCHAR(80) NOT NULL,
    symbol         VARCHAR(10) NOT NULL,
    decimal_places SMALLINT    NOT NULL DEFAULT 2 CHECK (decimal_places >= 0 AND decimal_places <= 6),
    is_base        BOOLEAN     NOT NULL DEFAULT FALSE,
    is_active      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_currency_single_base ON currency (is_base) WHERE is_base = TRUE;

COMMENT ON TABLE currency IS 'Master mata uang standar ISO 4217; hanya satu mata uang yang boleh menjadi base currency (IDR).';
COMMENT ON COLUMN currency.code IS 'Kode mata uang 3 huruf ISO 4217 (mis. IDR, USD, SGD).';
COMMENT ON COLUMN currency.decimal_places IS 'Jumlah angka desimal standar mata uang (IDR = 0, USD = 2).';
COMMENT ON COLUMN currency.is_base IS 'Penanda mata uang utama pelaporan (hanya satu baris bernilai TRUE).';

-- 2. Histori Kurs Konversi ke IDR
CREATE TABLE exchange_rate (
    id             UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    currency_code  VARCHAR(3)     NOT NULL REFERENCES currency(code),
    rate_to_idr    NUMERIC(20, 6) NOT NULL CHECK (rate_to_idr > 0),
    effective_date DATE           NOT NULL,
    source         VARCHAR(60)    NOT NULL DEFAULT 'MANUAL',
    created_by     UUID,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_exchange_rate_currency_date UNIQUE (currency_code, effective_date)
);

COMMENT ON TABLE exchange_rate IS 'Histori kurs konversi mata uang asing terhadap IDR per tanggal efektif.';
COMMENT ON COLUMN exchange_rate.rate_to_idr IS 'Nilai tukar 1 unit mata uang terhadap IDR dengan presisi NUMERIC(20,6).';
COMMENT ON COLUMN exchange_rate.effective_date IS 'Tanggal bisnis berlakunya kurs konversi.';

-- 3. Entitas Perusahaan (Multi-Entity)
CREATE TABLE company_entity (
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    code               VARCHAR(32)  NOT NULL,
    name               VARCHAR(150) NOT NULL,
    tax_id             VARCHAR(40),
    base_currency_code VARCHAR(3)   NOT NULL DEFAULT 'IDR' REFERENCES currency(code),
    logo_object_key    VARCHAR(255),
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_company_entity_code UNIQUE (code)
);

COMMENT ON TABLE company_entity IS 'Master entitas perusahaan untuk isolasi data multi-entity.';
COMMENT ON COLUMN company_entity.code IS 'Kode unik global entitas perusahaan.';
COMMENT ON COLUMN company_entity.base_currency_code IS 'Kode mata uang dasar entitas (default IDR).';
COMMENT ON COLUMN company_entity.logo_object_key IS 'Object key logo perusahaan di RustFS (opsional).';

-- 4. Pengguna Sistem
CREATE TABLE app_user (
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    username           VARCHAR(64)  NOT NULL,
    email              VARCHAR(150) NOT NULL,
    full_name          VARCHAR(150) NOT NULL,
    password_hash      VARCHAR(255) NOT NULL,
    status             VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED', 'INACTIVE')),
    failed_login_count INTEGER      NOT NULL DEFAULT 0 CHECK (failed_login_count >= 0),
    locked_until       TIMESTAMPTZ,
    last_login_at      TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_app_user_username_ci ON app_user (LOWER(username));
CREATE UNIQUE INDEX uq_app_user_email_ci ON app_user (LOWER(email));

COMMENT ON TABLE app_user IS 'Master akun pengguna internal aplikasi frontend.';
COMMENT ON COLUMN app_user.username IS 'Username unik (case-insensitive) untuk login.';
COMMENT ON COLUMN app_user.email IS 'Email unik (case-insensitive) pengguna.';
COMMENT ON COLUMN app_user.status IS 'Status akun: ACTIVE, LOCKED (terkunci sementara), atau INACTIVE.';
COMMENT ON COLUMN app_user.failed_login_count IS 'Jumlah kegagalan login berturut-turut sebelum akun dikunci.';

-- 5. Role & Permission (RBAC)
CREATE TABLE app_role (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(50)  NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_app_role_code UNIQUE (code)
);

COMMENT ON TABLE app_role IS 'Master peran (role) RBAC sistem.';
COMMENT ON COLUMN app_role.is_system IS 'Menandakan role bawaan sistem yang tidak boleh dihapus sembarangan.';

CREATE TABLE app_permission (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(100) NOT NULL,
    module_code VARCHAR(50)  NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    description TEXT,
    CONSTRAINT uq_app_permission_code UNIQUE (code)
);

COMMENT ON TABLE app_permission IS 'Master izin granular berformat <modul>:<aksi>, mis. invoice:approve.';

CREATE TABLE role_permission (
    role_id       UUID NOT NULL REFERENCES app_role(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES app_permission(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

COMMENT ON TABLE role_permission IS 'Pemetaan many-to-many antara role dan permission.';

-- 6. Cakupan Akses Pengguna per Entitas & Site
CREATE TABLE user_entity_access (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID        NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    entity_id       UUID        NOT NULL REFERENCES company_entity(id),
    role_id         UUID        NOT NULL REFERENCES app_role(id),
    site_scope_mode VARCHAR(20) NOT NULL DEFAULT 'ALL_SITES' CHECK (site_scope_mode IN ('ALL_SITES', 'SELECTED_SITES')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_entity_role UNIQUE (user_id, entity_id, role_id)
);

CREATE INDEX idx_user_entity_access_user ON user_entity_access (user_id, entity_id);

COMMENT ON TABLE user_entity_access IS 'Hak akses pengguna pada entitas perusahaan tertentu beserta role dan mode cakupan site.';
COMMENT ON COLUMN user_entity_access.site_scope_mode IS 'ALL_SITES untuk seluruh site entitas, atau SELECTED_SITES untuk site tertentu di user_site_access.';

CREATE TABLE user_site_access (
    user_id    UUID        NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    entity_id  UUID        NOT NULL REFERENCES company_entity(id),
    site_id    UUID        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, site_id)
);

CREATE INDEX idx_user_site_access_entity ON user_site_access (user_id, entity_id);

COMMENT ON TABLE user_site_access IS 'Daftar site spesifik yang dapat diakses pengguna ketika site_scope_mode = SELECTED_SITES.';

-- 7. Konfigurasi Pengingat (Reminder) & Notifikasi
CREATE TABLE reminder_setting (
    id            UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id     UUID        REFERENCES company_entity(id),
    module_code   VARCHAR(50) NOT NULL,
    reminder_type VARCHAR(60) NOT NULL,
    days_before   JSONB       NOT NULL DEFAULT '[]'::jsonb,
    target_roles  JSONB       NOT NULL DEFAULT '[]'::jsonb,
    is_enabled    BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_reminder_setting_scope
    ON reminder_setting (COALESCE(entity_id, '00000000-0000-0000-0000-000000000000'::uuid), module_code, reminder_type);

COMMENT ON TABLE reminder_setting IS 'Konfigurasi ambang hari pengingat per modul; entity_id NULL berarti default global.';
COMMENT ON COLUMN reminder_setting.days_before IS 'Array JSON jumlah hari sebelum jatuh tempo/kedaluwarsa (mis. [60, 30, 7]).';

CREATE TABLE notification (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id   UUID         NOT NULL REFERENCES company_entity(id),
    user_id     UUID         NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    module_code VARCHAR(50)  NOT NULL,
    ref_id      UUID,
    title       VARCHAR(200) NOT NULL,
    message     TEXT         NOT NULL,
    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notification_user_unread ON notification (user_id, is_read, created_at DESC);

COMMENT ON TABLE notification IS 'Notifikasi internal pengguna untuk reminder, approval, dan eskalasi.';

-- 8. API Client untuk Modul OpenAPI (Integrasi Eksternal)
CREATE TABLE api_client (
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id          UUID         NOT NULL REFERENCES company_entity(id),
    client_name        VARCHAR(120) NOT NULL,
    api_key_prefix     VARCHAR(16)  NOT NULL,
    api_key_hash       VARCHAR(255) NOT NULL,
    scopes             JSONB        NOT NULL DEFAULT '[]'::jsonb,
    rate_limit_per_min INTEGER      NOT NULL DEFAULT 60 CHECK (rate_limit_per_min > 0),
    expires_at         TIMESTAMPTZ,
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_api_client_prefix UNIQUE (api_key_prefix)
);

COMMENT ON TABLE api_client IS 'Kredensial API-to-API untuk layanan openapi; raw API key tidak pernah disimpan.';
COMMENT ON COLUMN api_client.api_key_prefix IS 'Prefix identifikasi API key untuk lookup cepat sebelum verifikasi hash.';

-- 9. Audit Trail Terpusat (Append-Only)
CREATE TABLE audit_log (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id           UUID        REFERENCES company_entity(id),
    actor_user_id       UUID        REFERENCES app_user(id),
    actor_api_client_id UUID        REFERENCES api_client(id),
    module_code         VARCHAR(50) NOT NULL,
    action              VARCHAR(60) NOT NULL,
    ref_type            VARCHAR(60),
    ref_id              UUID,
    before_data         JSONB,
    after_data          JSONB,
    reason              TEXT,
    ip_address          VARCHAR(64),
    user_agent          VARCHAR(512),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_log_entity_created ON audit_log (entity_id, created_at DESC);
CREATE INDEX idx_audit_log_module_ref ON audit_log (module_code, ref_id);

COMMENT ON TABLE audit_log IS 'Jejak audit terpusat bersifat append-only untuk seluruh operasi sensitif dan perubahan data kritis.';
COMMENT ON COLUMN audit_log.created_at IS 'Timestamp UTC terjadinya aksi (Instant/TIMESTAMPTZ).';

-- =============================================================================
-- Data Awal (Seed Baseline)
-- =============================================================================
INSERT INTO currency (code, name, symbol, decimal_places, is_base, is_active)
VALUES ('IDR', 'Indonesian Rupiah', 'Rp', 0, TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO app_role (code, name, description, is_system, is_active)
VALUES
    ('SYS_ADMIN', 'System Administrator', 'Pengelolaan entitas, user, role, konfigurasi pengingat, dan audit log', TRUE, TRUE),
    ('PROP_ASSET', 'Property & Asset', 'Pengelolaan site, ruang, utilisasi, dan inventaris aset', TRUE, TRUE),
    ('LEASE_LEGAL', 'Lease & Legal', 'Pengelolaan kontrak sewa, dokumen legal, dan perizinan', TRUE, TRUE),
    ('INSURANCE', 'Insurance & Compliance', 'Pengelolaan polis asuransi, klaim, dan pemantauan kedaluwarsa', TRUE, TRUE),
    ('VENDOR_MGR', 'Vendor Management', 'Pengelolaan rekanan, histori harga, dan evaluasi performa vendor', TRUE, TRUE),
    ('FINANCE_AP', 'Finance & Payment', 'Pencatatan invoice, penjadwalan pembayaran, dan realisasi bayar', TRUE, TRUE),
    ('REPORT_VIEWER', 'Reporting & Analytics', 'Akses dashboard manajemen, laporan biaya, dan produktivitas', TRUE, TRUE),
    ('AUDITOR', 'Auditor & Compliance', 'Akses baca audit log, konfigurasi, dan kepatuhan', TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;
