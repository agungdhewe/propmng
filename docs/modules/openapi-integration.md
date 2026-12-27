# Modul: Integrasi Eksternal (`openapi-integration`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mendefinisikan layanan **API-to-API** yang berjalan secara independen pada sub-project **`openapi`** (package `propmng.openapi`) untuk integrasi dengan aplikasi eksternal seperti **ERP / Sistem Akuntansi**, **BI / Data Warehouse**, atau aplikasi internal perusahaan lainnya.

Kontrak API sinkronisasi didefinisikan secara terpusat di [openapi.yaml](../../shared-contracts/openapi.yaml). Sesuai aturan arsitektur di `GEMINI.md`:
- `openapi` **tidak menggunakan session browser / CSRF cookie**; wajib menggunakan autentikasi API-to-API.
- `openapi` **tidak menjalankan migrasi Flyway** (`spring.flyway.enabled=false`).
- `frontend` **tidak memanggil** `openapi` (keduanya berkomunikasi langsung ke database PostgreSQL & Redis bersama).

**In-Scope:**
- Autentikasi API-to-API menggunakan kredensial `api_client` (API Key ter-hash di database + prefix identifikasi).
- **Rate limiting** per `api_client` berbasis **Redis** (*stateless*, aman untuk *horizontal scaling*).
- *Scope-based authorization* per endpoint dan **isolasi *multi-entity*** (`api_client.entity_id`).
- Endpoint sinkronisasi *read-only* data master & operasional (*sites*, *vendors*, *assets*, *lease-contracts*).
- Endpoint integrasi finansial: mengambil invoice `APPROVED` untuk diposting di ERP, serta menerima *callback*/pembaruan status pembayaran dari ERP dengan **`Idempotency-Key`**.
- Pencatatan **log permintaan integrasi (`integration_log`)** & **audit trail** untuk mutasi data.

**Out-of-Scope:**
- Manajemen user/role/login browser (dikelola eksklusif di `frontend`).
- Pengunggahan dokumen legal rahasia melalui API publik.

---

## 2. Entitas, Relasi & Aturan Data
Modul `openapi` menggunakan tabel bersama yang migrasinya dikelola oleh `frontend` di `shared-db/migrations/`.

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `api_client` *(didefinisikan di `auth-rbac-entity.md`)* | `id`, `entity_id`, `client_name`, `api_key_prefix`, `api_key_hash`, `scopes`, `rate_limit_per_min`, `expires_at`, `is_active` | Ya | Autentikasi berbasis header `X-API-Key` (atau `Authorization: Bearer <key>`). Hash diverifikasi secara *constant-time*. |
| `integration_log` | `id`, `entity_id`, `api_client_id`, `request_id`, `idempotency_key`, `http_method`, `endpoint`, `status_code`, `request_summary` (jsonb), `error_code`, `duration_ms`, `ip_address`, `created_at` | Ya | *Append-only*. Dilarang menyimpan raw API key, credential, atau payload sensitif penuh. |
| `integration_idempotency` | `id`, `entity_id`, `api_client_id`, `idempotency_key`, `endpoint`, `response_status`, `response_body` (jsonb), `created_at`, `expires_at` | Ya (untuk mutasi) | Unik `(api_client_id, idempotency_key, endpoint)`. Menjamin pemrosesan ulang *request* yang sama mengembalikan hasil konsisten tanpa duplikasi. |

---

## 3. Status & *State Machine*
Modul `openapi` tidak memiliki *state machine* entitas tersendiri. Setiap mutasi yang masuk melalui `openapi` wajib mematuhi *state machine* dan aturan validasi modul pemilik data (misalnya `invoice-payment.md`).

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity**: Setiap `api_client` terikat ke satu `entity_id`. Seluruh query dan mutasi di `openapi` **wajib** dibatasi hanya ke `entity_id` milik `api_client` tersebut (parameter `entity_id` dari payload tidak boleh melampaui hak akses `api_client`).
2. **Autentikasi & Kedaluwarsa**: Request tanpa API key valid, dengan `is_active = false`, atau melewati `expires_at` wajib ditolak dengan `401 Unauthorized` (tanpa membocorkan alasan internal detail).
3. **Scope-Based Access**: Setiap endpoint wajib memeriksa `scopes` pada `api_client` (mis. `sites:read`, `vendors:read`, `invoices:read`, `payments:write`). Request tanpa scope yang sesuai ditolak dengan `403 Forbidden`.
4. **Rate Limiting Berbasis Redis**:
   - Batas request per menit mengikuti `api_client.rate_limit_per_min` menggunakan counter terpusat di **Redis**.
   - Jika terlampaui, kembalikan `429 Too Many Requests` beserta header `Retry-After`.
5. **Idempotency untuk Mutasi**:
   - Semua endpoint `POST`/`PUT`/`PATCH` yang memutasi data (mis. pencatatan pembayaran dari ERP) **wajib** menyertakan header `Idempotency-Key`.
   - Permintaan ulang dengan `Idempotency-Key` yang sama dalam masa aktif akan mengembalikan response sebelumnya tanpa membuat transaksi ganda.
6. **Validasi & Error Handling Aman**:
   - Gunakan Bean Validation (`@Valid`) dan format error standar (mis. RFC 7807 / `ProblemDetail`).
   - Dilarang membocorkan *stack trace*, query SQL, atau detail infrastruktur internal pada response error.
7. **Presisi Data & Standar Waktu**:
   - Nominal uang dikirim sebagai string/decimal presisi (`BigDecimal`), kode mata uang ISO 4217, tanggal bisnis ISO-8601 (`YYYY-MM-DD`), timestamp teknis UTC (`Instant`).
8. **CORS & Security Headers**: Terapkan header keamanan standar (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, HSTS/TLS di gateway).

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: `openapi` **tidak menyediakan endpoint *hard delete*** untuk data bisnis apa pun.
- **Aturan & Batasan**:
  - `integration_log` bersifat *append-only*.
  - `integration_idempotency` dapat dibersihkan otomatis setelah melewati `expires_at` (mis. 7–30 hari) melalui *scheduled job* dengan *distributed lock*.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Pengingat Kedaluwarsa API Key** *(mengacu `reminder_setting`)*:
  - Pengingat ke `SYS_ADMIN` bila `api_client.expires_at` mendekati masa habis (mis. H-30 dan H-7) agar rotasi kunci dapat dilakukan tanpa *downtime*.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Pembersihan baris `integration_idempotency` yang sudah kedaluwarsa.
  - Pemeriksaan retensi `integration_log` (bila dikonfigurasi).

---

## 7. Audit Trail
- Seluruh mutasi data yang masuk melalui `openapi` wajib mencatat `audit_log` dengan mengisi `actor_api_client_id` (dan `actor_user_id = null`), termasuk `before_data`, `after_data`, dan `ip_address`.
- Seluruh request dicatat ringkasannya ke `integration_log`.

---

## 8. Hak Akses (*Scopes* API-to-API)

| Scope | Endpoint / Akses | Keterangan |
| :--- | :--- | :--- |
| `sites:read` | `GET /v1/sites` | Master *site* aktif milik entitas `api_client` |
| `vendors:read` | `GET /v1/vendors` | Master vendor aktif milik entitas `api_client` |
| `assets:read` | `GET /v1/assets` | Daftar aset aktif milik entitas `api_client` |
| `leases:read` | `GET /v1/lease-contracts` | Kontrak sewa & jadwal tagihan |
| `invoices:read` | `GET /v1/invoices` | Invoice `APPROVED`/`PARTIALLY_PAID`/`PAID` untuk sinkronisasi ERP |
| `payments:write` | `POST /v1/invoices/{invoiceId}/payments` | Pencatatan realisasi pembayaran dari ERP (wajib `Idempotency-Key`) |
| `budgets:write` | `POST /v1/budgets/sync` | *(Opsional)* sinkronisasi anggaran dari ERP |
| `analytics:read` | `GET /v1/analytics/monthly-site-cost` | *(Opsional)* ringkasan biaya bulanan dalam IDR |

---

## 9. Lampiran / Dokumen (RustFS)
- Modul `openapi` tidak menerima unggahan dokumen mentah dari eksternal secara default demi keamanan.

---

## 10. Integrasi & Endpoint
- **Backend `openapi`** (`propmng.openapi`):
  - Seluruh kontrak request/response, schema, kode error, dan contoh payload **wajib** disinkronkan di [openapi.yaml](../../shared-contracts/openapi.yaml).
  - Kesehatan layanan: `GET /actuator/health` (terbatas untuk monitoring internal / load balancer).
  - Endpoint bisnis berprefiks `/v1/...` sesuai tabel *Scopes* di atas.
- **Backend `frontend`** (`propmng.frontend`):
  - Mengelola pendaftaran, rotasi kunci, *scope*, dan penonaktifan `api_client` melalui menu `apiClients` (lihat `auth-rbac-entity.md`).
