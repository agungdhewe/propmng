# GEMINI.md — Instruksi AI & Aturan Teknis Property Management (`propmng`)

Dokumen ini adalah panduan utama bagi AI agent dalam merencanakan dan mengimplementasikan fitur pada project **Property Management (`propmng`)**.

---

## 1. Tech Stack

- **Bahasa & Runtime**: Java 25 (manfaatkan `record`, pattern matching, virtual threads bila relevan)
- **Base Package Java**:
  - Modul `frontend`: `propmng.frontend`
  - Modul `openapi`: `propmng.openapi`
- **Framework Backend**: Spring Boot (Gradle Groovy DSL `build.gradle`, dijalankan via `./gradlew` / `gradlew.bat`)
- **Database Utama**: PostgreSQL 18 (migrasi skema menggunakan Flyway di `shared-db/migrations/`)
- **Cache & Session / Pub-Sub**: Redis
- **Object Storage**: RustFS (S3-compatible storage untuk dokumen, foto properti, kontrak, bukti bayar, dll.)
- **Frontend**: Vanilla JS + Vanilla CSS + HTML5 (tanpa framework frontend eksternal)

---

## 2. Aturan Kerja AI (Wajib Dipatuhi)

1. **Multiplatform (Windows, Ubuntu, macOS)**
   - Dilarang melakukan hardcode path OS-spesifik (`\` atau `/`). Gunakan `Path.of(...)` dan environment variable / konfigurasi eksternal.
   - Pastikan `.gitattributes` menjaga line ending `LF` untuk script shell (`gradlew`, `*.sh`).
2. **Isolasi Modul & Single Source of Truth**
   - Project terdiri dari 2 sub-project independen yang berjalan di port berbeda (konfigurasi port diambil dari `.env`):
     - `frontend`: aplikasi web yang dibuka dari browser dan berkomunikasi dengan backend-nya sendiri (tidak memanggil `openapi`).
     - `openapi`: service API khusus untuk integrasi aplikasi eksternal/lainnya (harus menggunakan mekanisme autentikasi API-to-API, bukan session browser).
   - `openapi` tidak boleh mengaktifkan Flyway auto-migrate (`spring.flyway.enabled=false`).
   - `frontend` adalah satu-satunya modul yang menjalankan migrasi Flyway dari `shared-db/migrations/`.
   - Skema database PostgreSQL dikelola di `shared-db/migrations/` dengan konvensi penamaan Flyway `V<nomor>__<deskripsi_snake_case>.sql` (misal `V1__init_schema.sql`).
   - Kontrak API sinkronisasi didefinisikan di `shared-contracts/openapi.yaml`.
   - Aturan bisnis dasar, daftar modul, dan urutan alur kerja sistem mengacu pada `docs/business-rules.md`, sedangkan detail aturan per modul mengacu pada `docs/modules/<nama-modul>.md` (gunakan `docs/modules/_template.md` sebagai standar saat membuat dokumen modul baru).
3. **Arsitektur Frontend Modular (`frontend`, Vanilla JS & Vanilla CSS)**
   - Gunakan Vanilla HTML5, CSS, dan JavaScript modern (ES Modules) di `frontend/src/main/resources/static/`; jangan menambahkan framework frontend eksternal (React, Vue, Angular, dll).
   - `static/index.html` hanya berisi *shell* layout utama (navbar, sidebar, `#filterBarContainer`, `#content`, dan modal global bersama); jangan menumpuk markup spesifik menu di `index.html`.
   - Setiap menu wajib ditulis modular (1-ke-1) dengan memisahkan HTML dari JS:
     - **View HTML** di `frontend/src/main/resources/static/views/menus/<namaMenu>.html` (menggunakan `<template data-tpl="...">` untuk `filter`, `actions`, `view`, `detail`, `form`, `modal`, dll.)
     - **Logika JS** di `frontend/src/main/resources/static/js/menus/<namaMenu>.js` (logika bisnis, event handler, dan fetch API) dan dirender melalui `static/js/core/template.js` (`renderTemplate`, `renderList`, `fillForm`).
   - **Dilarang menulis markup HTML inline** di dalam `static/js/menus/*.js` agar kode tetap *readable* dan *editable*.
   - Manfaatkan komponen UI dari `frontend/src/main/resources/static/js/core/ui.js`.
4. **Kualitas & Keamanan**
   - Tidak boleh ada credential, token, atau secret hardcoded di repository (gunakan environment variable / konfigurasi eksternal).
   - Pastikan `.gitignore` selalu mengecualikan file sensitif (`.env`, `*.key`, `*.pem`, `*.p12`, `*.jks`, `application-secret.*`, dll.).
   - Operasi sensitif (perubahan harga sewa, pembatalan kontrak, void pembayaran, penghapusan aset) wajib mencatat **audit trail**.
   - **Null Type Safety & Null Analysis (Wajib)**:
     - Project mengaktifkan **Java Null Analysis** (`@NonNull` / `@Nullable` / `@NonNullApi`). Setiap kode Java yang di-generate wajib bebas dari *null-safety warning/error*.
     - Gunakan anotasi `org.springframework.lang.NonNullApi` dan `org.springframework.lang.NonNullFields` pada `package-info.java` di setiap package produksi, serta `org.springframework.lang.Nullable` / `org.springframework.lang.NonNull` secara eksplisit pada parameter, return type, dan field yang dapat bernilai `null`.
     - Selalu lakukan *null guard* (`if (x != null)`, `Objects.requireNonNull(...)`, `Objects.requireNonNullElse(...)`, atau `Optional.ofNullable(...)`) sebelum mendereferensi nilai `@Nullable` atau meneruskannya ke parameter `@NonNull`.
     - Field/kolom database yang bersifat opsional (nullable) pada entity/DTO/record wajib diberi `@Nullable` beserta getter-nya.
   - Fitur kritikal wajib disertai unit/integration test yang dapat dijalankan via `./gradlew test`.
   - **Keamanan Aplikasi (OWASP):**
     - Wajib menggunakan *parameterized query* / *prepared statement* (cegah SQL Injection); di frontend Vanilla JS, dilarang merender input user ke `innerHTML` tanpa `escapeHtml(...)` atau gunakan `textContent` (cegah XSS).
     - Terapkan validasi otorisasi berbasis role dan kepemilikan data di setiap endpoint (cegah *IDOR / Broken Object Level Authorization*).
     - `frontend` wajib menggunakan cookie `HttpOnly`, `Secure`, `SameSite`, serta proteksi CSRF untuk mutasi; `openapi` dan endpoint sensitif (login/reset) wajib menggunakan *rate limiting* berbasis Redis.
     - Validasi seluruh input di backend (`@Valid` / Bean Validation); untuk upload ke RustFS, validasi tipe MIME, ukuran maksimal, dan gunakan nama file acak/UUID (cegah *path traversal*).
     - Jangan membocorkan *stack trace* atau detail internal pada response error; terapkan CORS ketat dan *security headers* standar (`X-Content-Type-Options`, `X-Frame-Options`, CSP).
5. **Stateless & Horizontal Scaling**
   - Aplikasi harus bersifat *stateless* agar dapat dijalankan dalam banyak instance di belakang load balancer.
   - Dilarang menyimpan state/session, cache, atau rate-limit di memori lokal JVM; gunakan **Redis** (termasuk Pub/Sub untuk event real-time antar-instance).
   - Dilarang menyimpan file upload (dokumen, foto properti, kontrak, bukti bayar) di disk lokal; gunakan **RustFS (S3-compatible object storage)**.
   - Aset spesifik client (logo, favicon, kop surat, template dokumen) yang tidak boleh masuk repositori disimpan di `client-assets/` (di-ignore di `.gitignore`) dan diakses melalui konfigurasi `.env` (`CLIENT_ASSETS_PATH`) atau RustFS dengan *fallback* aset default.
   - Scheduled job / background task (`@Scheduled`) wajib menggunakan *distributed lock* (misalnya Redis lock / ShedLock) agar tidak dieksekusi ganda oleh beberapa instance.
6. **Aturan Domain & Konsistensi Data**
   - **Multi-Entity Isolation**: Sistem mendukung banyak perusahaan (*multi-entity*). Setiap tabel operasional yang relevan wajib memiliki referensi entitas perusahaan (dan *site* bila berlaku), serta seluruh query dan endpoint wajib memvalidasi cakupan akses entitas/site pengguna untuk mencegah kebocoran data lintas perusahaan.
   - **Multi-Currency & Presisi Finansial**: Sistem mendukung banyak mata uang dengan **IDR** sebagai mata uang utama. Wajib menggunakan `BigDecimal` di Java dan `NUMERIC` di PostgreSQL (dilarang menggunakan `double`/`float`) untuk seluruh nominal uang, kurs konversi, biaya sewa, budget, invoice, dan luas (`m²`). Simpan mata uang transaksi (ISO 4217), nominal asli, kurs, dan nominal ekuivalen IDR pada transaksi lintas mata uang.
   - **Standar Tanggal & Waktu**: Gunakan `LocalDate` untuk tanggal bisnis (awal/akhir kontrak, kedaluwarsa izin/asuransi, jatuh tempo invoice) dan `Instant`/`OffsetDateTime` (UTC) untuk timestamp teknis & audit trail.
   - **Anti-Duplikasi Transaksi**: Operasi invoice/pembayaran wajib menerapkan *unique constraint* di database (sesuai definisi bisnis modul) dan transaksi database yang aman untuk mencegah duplikasi atau pembayaran ganda.
   - **Dokumentasi Skema Database**: Pada setiap migrasi Flyway di `shared-db/migrations/`, sebisa mungkin wajib menambahkan deskripsi tabel dan kolom menggunakan `COMMENT ON TABLE <nama_tabel> IS '...'` dan `COMMENT ON COLUMN <nama_tabel>.<nama_kolom> IS '...'` di PostgreSQL agar struktur database mudah dipahami dan dipelihara.
   - **Kepatuhan pada Spesifikasi Modul**: AI wajib mengikuti definisi *state machine* (status & transisi), kebijakan *soft delete* / *hard delete*, serta parameter konfigurasi pengingat (*reminder*) yang tertulis di `docs/modules/<nama-modul>.md` tanpa mengarang aturan sendiri.
