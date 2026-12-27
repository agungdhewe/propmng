# Property Management (`propmng`)

> **`propmng` bukan sekadar sistem pencatatan properti, melainkan platform strategis untuk mengoptimalkan biaya properti, memperkuat tata kelola (*corporate governance*), dan meningkatkan produktivitas karyawan.**

---

## 1. Ringkasan Bisnis (*Business Brief*)

`propmng` dirancang untuk mengubah pengelolaan properti dari proses manual yang tersebar menjadi platform terpusat lintas entitas dan *site* (cabang).

**Tiga hasil strategis utama:**
1. **Cost Optimization** — Mengendalikan dan mengoptimalkan biaya sewa, *maintenance*, dan operasional lintas cabang, termasuk mencegah denda keterlambatan dan pembayaran ganda.
2. **Governance & Risk Control** — Meningkatkan transparansi, kepatuhan dokumen/izin/asuransi, kontrol masa berlaku kontrak, serta kesiapan *audit trail* untuk transaksi sensitif.
3. **People Productivity** — Mengurangi pekerjaan administratif manual (dengan *My Worklist*, *reminder* otomatis, dan *workflow approval* terintegrasi) serta menyediakan visibilitas beban kerja tim melalui modul `reporting-analytics`.

Untuk detail konteks bisnis dan aturan operasional, lihat:
- [docs/business-brief.md](docs/business-brief.md)
- [docs/business-rules.md](docs/business-rules.md)

---

## 2. Arsitektur & Tech Stack

Project ini terdiri dari 2 sub-project Spring Boot independen (konfigurasi di [`settings.gradle`](settings.gradle) dan [`build.gradle`](build.gradle)):

- **`frontend`** (default port `8080`): Aplikasi web utama (Vanilla HTML5, CSS, ES Modules JS) dan backend-nya. **Satu-satunya modul yang menjalankan migrasi Flyway** (`shared-db/migrations/`).
- **`openapi`** (default port `8081`): Service API terpisah untuk integrasi sistem eksternal (`spring.flyway.enabled=false`).

**Tech Stack:**
- **Bahasa & Runtime**: Java 25
- **Framework**: Spring Boot 3.5.0 (Gradle Groovy DSL)
- **Database**: PostgreSQL 18 + Flyway (`shared-db/migrations/`)
- **Cache & Session**: Redis (Spring Session Data Redis)
- **Object Storage**: RustFS (S3-compatible)
- **Frontend**: Vanilla JS + Vanilla CSS + HTML5

---

## 3. Prasyarat (*Prerequisites*)

Pastikan komponen berikut tersedia sebelum menjalankan atau men-deploy aplikasi:
1. **Java JDK 25** (Gradle toolchain menggunakan `JavaLanguageVersion.of(25)`).
2. **PostgreSQL 18** — database dan user sudah dibuat (misal database `propmng`).
3. **Redis** — untuk session & cache terdistribusi (wajib untuk *horizontal scaling*).
4. **RustFS** (atau object storage S3-compatible) — berjalan dan memiliki bucket sesuai konfigurasi (default: `propmng-files`).

---

## 4. Konfigurasi Environment (`.env`)

Salin template konfigurasi [`.env.example`](.env.example) menjadi `.env`:

```bash
cp .env.example .env
```

Sesuaikan nilai di `.env` sesuai environment (local / staging / production):

| Variabel | Keterangan | Default / Contoh |
| :--- | :--- | :--- |
| `SPRING_FRONTEND_PORT` | Port aplikasi `frontend` | `8080` |
| `SPRING_OPENAPI_PORT` | Port service `openapi` | `8081` |
| `SPRING_DATASOURCE_URL` | JDBC URL PostgreSQL 18 | `jdbc:postgresql://localhost:5432/propmng` |
| `SPRING_DATASOURCE_USERNAME` | Username database | `propmng_user` |
| `SPRING_DATASOURCE_PASSWORD` | Password database | *(wajib diisi)* |
| `SPRING_SESSION_STORE_TYPE` | `redis` (disarankan/multi-instance) atau `none` (in-memory) | `redis` |
| `SPRING_SESSION_COOKIE_SECURE` | `false` untuk HTTP lokal (`localhost`), **wajib `true`** untuk HTTPS production | `true` |
| `SPRING_DATA_REDIS_HOST` / `PORT` / `PASSWORD` | Koneksi Redis | `localhost` / `6379` |
| `RUSTFS_ENDPOINT` | URL endpoint RustFS | `http://localhost:9000` |
| `RUSTFS_REGION` | Region S3 untuk signing (`us-east-1` untuk RustFS lokal/self-hosted) | `us-east-1` |
| `RUSTFS_BUCKET` | Nama bucket object storage | `propmng-files` |
| `RUSTFS_ACCESS_KEY` / `RUSTFS_SECRET_KEY` | Kredensial RustFS | *(wajib diisi)* |
| `CLIENT_ASSETS_PATH` | Path folder aset spesifik client (logo, favicon, kop surat) | `./client-assets` |

> **Catatan Lokal HTTP:** Jika menjalankan `frontend` di `http://localhost:8080` tanpa HTTPS, ubah `SPRING_SESSION_COOKIE_SECURE=false` di `.env` agar browser dapat menyimpan cookie session `PROPMNG_SESSION`.

---

## 5. Test, Build, Rebuild, dan Running

Gunakan `./gradlew` di Linux/macOS atau `gradlew.bat` di Windows.

### A. Menjalankan Test
```bash
# Seluruh modul
./gradlew test

# Per modul
./gradlew :frontend:test
./gradlew :openapi:test
```

### B. Build & Rebuild
```bash
# Build standar (compile, test, dan package JAR)
./gradlew build

# Rebuild bersih (hapus artefak build lama lalu build ulang)
./gradlew clean build

# Build executable JAR saja tanpa menjalankan ulang seluruh task non-jar
./gradlew bootJar

# Build JAR tanpa menjalankan test (jika diperlukan saat packaging cepat)
./gradlew clean bootJar -x test
```

Output JAR akan dihasilkan di:
- `frontend/build/libs/frontend-0.1.0-SNAPSHOT.jar`
- `openapi/build/libs/openapi-0.1.0-SNAPSHOT.jar`

### C. Running (Development)
Jalankan masing-masing modul di terminal terpisah:

```bash
# 1. Jalankan frontend terlebih dahulu (menjalankan migrasi Flyway otomatis)
./gradlew :frontend:bootRun

# 2. Jalankan openapi
./gradlew :openapi:bootRun
```

### D. Running dari Hasil Build JAR (Staging / Production)
Pastikan `.env` berada di direktori kerja saat menjalankan perintah (atau inject sebagai environment variable OS/container):

```bash
# Jalankan frontend
java -jar frontend/build/libs/frontend-0.1.0-SNAPSHOT.jar

# Jalankan openapi
java -jar openapi/build/libs/openapi-0.1.0-SNAPSHOT.jar
```

---

## 6. Checklist Teknis Deploy & Operasional

1. **Urutan Startup & Migrasi Database**:
   - Pastikan **PostgreSQL 18**, **Redis**, dan **RustFS** (beserta bucket `RUSTFS_BUCKET`) sudah aktif sebelum aplikasi dijalankan.
   - Jalankan **`frontend` terlebih dahulu** (atau pastikan migrasi Flyway selesai) sebelum `openapi`. Keduanya menggunakan `spring.jpa.hibernate.ddl-auto=validate`, sehingga `openapi` akan gagal start jika skema database belum dimigrasi oleh `frontend`.
2. **Reverse Proxy & HTTPS (Production)**:
   - Tempatkan `frontend` dan `openapi` di belakang reverse proxy (Nginx / Caddy / Load Balancer) dengan TLS/HTTPS.
   - Aktifkan `SPRING_SESSION_COOKIE_SECURE=true` agar cookie session (`HttpOnly`, `SameSite=lax`) hanya dikirim melalui HTTPS.
   - Jika memakai reverse proxy untuk upload dokumen, sesuaikan limit body proxy (batas default aplikasi di `frontend` adalah `20MB` per file / `25MB` per request).
3. **Stateless & Horizontal Scaling**:
   - Gunakan `SPRING_SESSION_STORE_TYPE=redis` agar session tidak tersimpan di memori lokal JVM saat menjalankan lebih dari 1 instance di belakang load balancer.
   - Jangan menyimpan file upload di disk lokal; seluruh dokumen dan foto properti disimpan ke RustFS.
4. **Aset Client (`client-assets`)**:
   - Direktori `client-assets/` di-ignore oleh Git. Saat deploy, sediakan folder aset client di server/volume container dan arahkan melalui `CLIENT_ASSETS_PATH`.
5. **Keamanan & Secrets**:
   - Jangan pernah commit file `.env`, sertifikat, atau kredensial ke repository.
   - Ganti seluruh nilai placeholder (`change_me`, `change_me_access_key`, `change_me_secret_key`) sebelum deploy.
