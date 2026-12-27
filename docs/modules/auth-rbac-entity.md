# Modul: Entitas, RBAC & Konfigurasi (`auth-rbac-entity`)

---

## 1. Tujuan & Ruang Lingkup
Modul fondasi ini menyediakan tata kelola akses, isolasi data antar-perusahaan (*multi-entity*), konfigurasi mata uang, parameter pengingat (*reminder*), notifikasi, serta *audit trail* terpusat bagi seluruh modul lain di **`propmng`**.

**In-Scope:**
- Master **Entitas Perusahaan** (*multi-entity*).
- Manajemen **Pengguna**, **Role**, **Permission**, dan pemetaan cakupan akses per **entitas** dan/atau ***site***.
- Prinsip **Segregation of Duties (SoD)** dan autentikasi:
  - `frontend`: session berbasis cookie `HttpOnly`, `Secure`, `SameSite` di **Redis** + proteksi CSRF.
  - `openapi`: kredensial **API-to-API** (*API key / client credential* ter-hash) + *rate limiting* Redis (tanpa session browser).
- Master **Mata Uang** (ISO 4217) dengan **IDR** sebagai mata uang utama dan histori **Kurs Konversi**.
- **Konfigurasi Pengingat (*Reminder*)** dinamis per modul dan/atau per entitas.
- **Notifikasi** internal pengguna (terkait *reminder*, *approval*, dan eskalasi).
- ***Audit Trail*** terpusat yang bersifat *append-only* (tidak dapat diubah/dihapus).

**Out-of-Scope:**
- Struktur detail cabang/*site* & ruang (didefinisikan di `site-space.md`).
- *Single Sign-On* (SSO/OIDC/LDAP) eksternal — dapat ditambahkan sebagai fase lanjutan tanpa mengubah model role/izin internal.

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `company_entity` | `id`, `code`, `name`, `tax_id`, `base_currency_code`, `is_active` | Ya | `code` unik global. `base_currency_code` default `IDR` (ISO 4217). |
| `app_user` | `id`, `username`, `email`, `full_name`, `password_hash`, `status`, `failed_login_count`, `locked_until`, `last_login_at` | Ya | `username` & `email` unik global (*case-insensitive*). Password di-hash Argon2id/BCrypt. |
| `app_role` | `id`, `code`, `name`, `description`, `is_system`, `is_active` | Ya | `code` unik global (mis. `SYS_ADMIN`, `PROP_ASSET`, `LEASE_LEGAL`, `INSURANCE`, `VENDOR_MGR`, `FINANCE_AP`, `REPORT_VIEWER`). |
| `app_permission` | `id`, `code`, `module_code`, `action`, `description` | Ya | `code` unik global (format `<modul>:<aksi>`, mis. `invoice:create`, `invoice:approve`). |
| `role_permission` | `role_id`, `permission_id` | Ya | PK komposit `(role_id, permission_id)`. |
| `user_entity_access` | `id`, `user_id`, `entity_id`, `role_id`, `site_scope_mode` | Ya | `site_scope_mode`: `ALL_SITES` atau `SELECTED_SITES`. Unik `(user_id, entity_id, role_id)`. |
| `user_site_access` | `user_id`, `entity_id`, `site_id` | Kondisional | Wajib diisi bila `site_scope_mode = SELECTED_SITES`. PK komposit `(user_id, site_id)`. |
| `currency` | `code`, `name`, `symbol`, `decimal_places`, `is_base`, `is_active` | Ya | `code` ISO 4217 (PK). Hanya **satu** baris yang boleh `is_base = true` (`IDR`). |
| `exchange_rate` | `id`, `currency_code`, `rate_to_idr`, `effective_date`, `source` | Ya | `rate_to_idr` bertipe `NUMERIC(20,6)` (> 0). Unik `(currency_code, effective_date)`. |
| `reminder_setting` | `id`, `entity_id`, `module_code`, `reminder_type`, `days_before` (int[] / jsonb), `target_roles`, `is_enabled` | Ya | `entity_id` nullable (jika null = default global). Unik `(COALESCE(entity_id, nil), module_code, reminder_type)`. |
| `notification` | `id`, `entity_id`, `user_id`, `module_code`, `ref_id`, `title`, `message`, `is_read`, `read_at`, `created_at` | Ya | Index pada `(user_id, is_read, created_at DESC)`. |
| `api_client` | `id`, `entity_id`, `client_name`, `api_key_prefix`, `api_key_hash`, `scopes`, `rate_limit_per_min`, `expires_at`, `is_active` | Ya | Digunakan khusus oleh modul `openapi`. Raw API key **tidak pernah** disimpan. |
| `audit_log` | `id`, `entity_id`, `actor_user_id`, `actor_api_client_id`, `module_code`, `action`, `ref_type`, `ref_id`, `before_data` (jsonb), `after_data` (jsonb), `reason`, `ip_address`, `user_agent`, `created_at` | Ya | *Append-only*. Timestamp `Instant` / `TIMESTAMPTZ` (UTC). |

---

## 3. Status & *State Machine*

### Status Pengguna (`app_user.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `ACTIVE` | Gagal login ≥ 5 kali berturut-turut | `LOCKED` | Akun terkunci sementara (mis. 15 menit via `locked_until` + Redis). |
| `LOCKED` | Masa kunci habis / Unlock oleh Admin | `ACTIVE` | `failed_login_count` di-reset ke 0; dicatat ke `audit_log`. |
| `ACTIVE` / `LOCKED` | Nonaktifkan oleh Admin | `INACTIVE` | Seluruh session Redis user langsung di-revoke; tidak dapat login. |
| `INACTIVE` | Aktifkan kembali oleh Admin | `ACTIVE` | Dicatat ke `audit_log`. |

### Status Entitas / Role / API Client
- Menggunakan flag `is_active` (`true` / `false`). Menonaktifkan `company_entity` atau `api_client` langsung memblokir akses operasional/API terkait.

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity**: Setiap request operasional pada modul lain wajib memeriksa apakah `user` memiliki `user_entity_access` ke `entity_id` target (dan `site_id` bila `site_scope_mode = SELECTED_SITES`).
2. **Mata Uang Utama (IDR)**: `currency` dengan `is_base = true` (`IDR`) tidak boleh dinonaktifkan atau dihapus; kurs `IDR` terhadap `IDR` selalu `1`.
3. **Presisi Finansial**: `exchange_rate.rate_to_idr` wajib menggunakan `BigDecimal` / `NUMERIC(20,6)` dan bernilai > 0.
4. **Segregation of Duties (SoD)**:
   - Setiap modul transaksional wajib memvalidasi `created_by != approved_by` untuk transaksi kritis.
   - `SYS_ADMIN` tidak secara otomatis memiliki izin `approve` finansial kecuali ditetapkan secara eksplisit sesuai kebijakan organisasi.
5. **Keamanan Login & API Client**:
   - *Rate limiting* berbasis Redis pada endpoint login, reset password, dan seluruh endpoint `openapi`.
   - API key `openapi` hanya ditampilkan **satu kali** saat dibuat atau dirotasi; yang disimpan di DB hanya hash dan prefix identifikasi.
6. **Immutability Audit Log**: Tabel `audit_log` bersifat *append-only* (tidak ada endpoint `UPDATE` maupun `DELETE`).

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* / Nonaktifkan (`is_active = false` atau `status = INACTIVE`)**.
- **Aturan & Batasan**:
  - `company_entity`, `app_user`, `app_role`, `currency`, `api_client`: **dilarang *hard delete*** jika sudah memiliki riwayat/referensi; hanya boleh dinonaktifkan.
  - `user_entity_access`, `user_site_access`, `role_permission`: boleh di-*hard delete* saat pencabutan hak akses (perubahan wajib dicatat ke `audit_log`).
  - `reminder_setting`: boleh di-*hard delete* (kembali ke default global jika setting entitas dihapus) atau dinonaktifkan (`is_enabled = false`).
  - `audit_log`: **dilarang** dihapus oleh aplikasi maupun pengguna biasa.
- **Dampak ke Data Terkait**: Menonaktifkan user otomatis mencabut session aktif di Redis; menonaktifkan `api_client` langsung menolak request `openapi` berikutnya.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat**: Tabel `reminder_setting` menjadi pusat konfigurasi pengingat lintas modul (contoh default kontrak `days_before = [60, 30]`, dapat dioverride per entitas/modul).
- **Job Terjadwal** *(wajib menggunakan distributed lock Redis/ShedLock)*:
  - Pembersihan/evaluasi notifikasi lama sesuai kebijakan retensi (bila dikonfigurasi).
  - *Hook* pengingat kedaluwarsa dijalankan oleh masing-masing modul pemilik data (`lease-contract`, `legal-permit`, `insurance`, `inspection`, `invoice-payment`) dengan membaca parameter dari `reminder_setting`.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log` (menyimpan `actor`, `created_at` UTC, `action`, `before_data`, `after_data`, `reason`, `ip_address`, `user_agent`):
- Login berhasil/gagal, logout, akun terkunci/unlock, reset password.
- Create/update/nonaktifkan `company_entity`, `app_user`, `app_role`, `api_client` (tanpa mencatat secret/hash).
- Perubahan mapping `role_permission`, `user_entity_access`, `user_site_access`.
- Perubahan kurs mata uang (`exchange_rate`) dan `reminder_setting`.
- Rotasi/pencabutan `api_client` key.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Entity & User | Role & Permission | Currency & Kurs | Reminder Setting | API Client | Audit Log | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `SYS_ADMIN` | CRUD (nonaktif) | CRUD | CRUD | CRUD | CRUD | Read | Semua entitas (atau sesuai assignment) |
| `AUDITOR` / `COMPLIANCE` | Read | Read | Read | Read | Read (metadata) | Read | Entitas yang ditugaskan |
| Role Operasional Lainnya | Read (entitas sendiri) | — | Read | Read | — | — | Entitas & *site* yang ditugaskan |

---

## 9. Lampiran / Dokumen (RustFS)
- Logo entitas perusahaan (opsional, PNG/JPEG/WebP/SVG aman, maks. 2 MB) disimpan di RustFS atau diambil dari `CLIENT_ASSETS_PATH` sesuai `.env` dengan *fallback* logo default.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Autentikasi: `/api/auth/login`, `/api/auth/logout`, `/api/auth/me`, `/api/auth/change-password`.
  - Master & Pengaturan: `/api/entities`, `/api/users`, `/api/roles`, `/api/permissions`, `/api/currencies`, `/api/exchange-rates`, `/api/reminder-settings`, `/api/api-clients`.
  - Notifikasi & Audit: `/api/notifications`, `/api/audit-logs`.
  - View & JS modular:
    - `views/menus/entities.html` + `js/menus/entities.js`
    - `views/menus/users.html` + `js/menus/users.js`
    - `views/menus/roles.html` + `js/menus/roles.js`
    - `views/menus/currencies.html` + `js/menus/currencies.js`
    - `views/menus/reminderSettings.html` + `js/menus/reminderSettings.js`
    - `views/menus/apiClients.html` + `js/menus/apiClients.js`
    - `views/menus/auditLogs.html` + `js/menus/auditLogs.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak mengekspos endpoint manajemen user/role; hanya menggunakan tabel `api_client` (via *API key filter* & *rate limiting* Redis) untuk memvalidasi request integrasi eksternal sesuai `shared-contracts/openapi.yaml`.
