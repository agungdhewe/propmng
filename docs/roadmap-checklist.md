# Roadmap & Checklist Pengembangan — `propmng`

Dokumen ini melacak progres perancangan, spesifikasi, dan implementasi aplikasi **Property Management (`propmng`)**. Referensi aturan bisnis dan peta modul ada di [business-rules.md](business-rules.md).

---

## A. Finalisasi Dokumen Desain Utama
- [x] Pisahkan konteks strategis & KPI ke [business-brief.md](business-brief.md)
- [x] Lengkapi Bagian 5.F–5.H (Fungsi Role & SoD, *Workflow Approval* Terdokumentasi, *Data Completeness* & *My Worklist*) di [business-rules.md](business-rules.md)
- [ ] Review & setujui daftar modul di [business-rules.md](business-rules.md) (tambah/kurangi/gabung jika perlu, termasuk keputusan soal modul Utilitas & Pajak Properti)
- [ ] Finalisasi matriks izin detail per modul saat menyusun `docs/modules/auth-rbac-entity.md`

---

## B. Spesifikasi Detail Per Modul (`docs/modules/`)
*(Gunakan [_template.md](modules/_template.md) sebagai standar)*

- [x] `docs/modules/auth-rbac-entity.md`
- [x] `docs/modules/site-space.md`
- [x] `docs/modules/vendor.md`
- [x] `docs/modules/asset.md`
- [x] `docs/modules/lease-contract.md`
- [x] `docs/modules/legal-permit.md`
- [x] `docs/modules/insurance.md`
- [x] `docs/modules/maintenance.md`
- [x] `docs/modules/inspection.md`
- [x] `docs/modules/budget.md`
- [x] `docs/modules/invoice-payment.md`
- [x] `docs/modules/reporting-analytics.md`
- [x] `docs/modules/openapi-integration.md`

---

## C. Persiapan Fondasi Teknis
- [ ] Siapkan konfigurasi Gradle sub-project (`frontend` & `openapi`) dengan Java 25 dan package `propmng.frontend` / `propmng.openapi`
- [ ] Siapkan konfigurasi `.env` / `application.yml` untuk PostgreSQL 18, Redis, RustFS (S3), dan Flyway (`frontend`: enabled, `openapi`: disabled)
- [ ] Siapkan shell layout modular frontend (`static/index.html`, `js/core/template.js`, `js/core/ui.js`)
- [ ] Siapkan migrasi awal Flyway `V1__init_schema.sql` di `shared-db/migrations/`
- [ ] Siapkan autentikasi session (`HttpOnly`, `Secure`, `SameSite`, CSRF), *distributed lock* untuk `@Scheduled`, dan helper *audit trail*

---

## D. Implementasi Bertahap per Fase
- [ ] **Fase 0**: Entitas/RBAC/Konfigurasi → Site & Ruang → Vendor → Aset Site
- [ ] **Fase 1**: Kontrak Sewa → Legal & Perizinan → Asuransi
- [ ] **Fase 2**: Maintenance & Work Order → Inspeksi Berkala → Budgeting → Invoice & Pembayaran
- [ ] **Fase 3**: Dashboard & Laporan Manajemen → Integrasi Eksternal (`openapi`)

---

## E. Checklist Standar Tiap Modul (Definition of Done)
*(Verifikasi setiap kali menyelesaikan 1 modul)*

- [ ] Migrasi Flyway di `shared-db/migrations/` sudah memiliki `entity_id` (*multi-entity*), `NUMERIC` untuk uang/luas, *unique constraint* anti-duplikasi, serta `COMMENT ON TABLE` & `COMMENT ON COLUMN` untuk deskripsi tabel/field
- [ ] Kebijakan *soft delete* / *hard delete* & *state machine* sesuai `docs/modules/<nama-modul>.md`
- [ ] Backend memvalidasi otorisasi role + cakupan entitas/*site* (anti-IDOR) dan input (`@Valid`)
- [ ] Operasi sensitif tercatat di *audit trail*
- [ ] Frontend modular 1-ke-1 (`views/menus/<namaMenu>.html` + `js/menus/<namaMenu>.js`), tanpa HTML inline di JS, aman XSS
- [ ] Unit/integration test lulus via `./gradlew test`
