# Modul: Dashboard & Laporan Manajemen (`reporting-analytics`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini menyajikan **pusat analitik, dashboard eksekutif, *My Worklist* harian PIC, indikator kelengkapan data (*data completeness*), dan *Employee Workload & Performance Dashboard*** bagi seluruh entitas perusahaan (*multi-entity*) dalam mata uang utama **IDR**.

Mendukung tujuan bisnis utama: **Management Decision Support** (data aktual terpusat, tren biaya, identifikasi lokasi biaya tinggi), **Financial Control & Transparency** (*budget vs actual*, *cost per sqm*, histori harga vendor), **Asset Optimization** (utilisasi ruang), **Risk & Compliance** (monitoring *expiry*), dan **People Productivity**.

**In-Scope:**
- **Dashboard Eksekutif & Keuangan**: ringkasan total biaya (IDR), *budget vs actual*, *cost per sqm* per *site*, tren biaya bulanan/tahunan, daftar lokasi dengan pengeluaran tertinggi / anomali biaya.
- **Dashboard Utilisasi Ruang & Aset**: tingkat okupansi/utilisasi ruang, daftar ruang `VACANT`/`UNDERUTILIZED`, daftar aset `IDLE` atau kondisi buruk.
- **Dashboard Kepatuhan & Risiko**: kontrak, izin, asuransi akan kedaluwarsa (`EXPIRING_SOON` / `EXPIRED`), *coverage gap* asuransi, temuan inspeksi `HIGH`/`CRITICAL` yang terbuka.
- **Dashboard Vendor**: tren kenaikan harga vendor dan perbandingan skor evaluasi performa vendor.
- ***My Worklist* (Ringkasan Harian PIC)**: tugas hari ini, *outstanding task*, kontrak akan berakhir, invoice jatuh tempo, *approval* tertunda, dokumen belum lengkap, vendor perlu dievaluasi, dan *site* anomali biaya.
- ***Employee Workload & Performance Dashboard***: jumlah tugas/kontrak/invoice yang ditangani per PIC, *approval* tertunda, penyelesaian tepat waktu, dan produktivitas bulanan.
- **Ekspor Laporan** (CSV/XLSX/PDF) dengan pencatatan *audit trail* untuk ekspor data sensitif.

**Out-of-Scope:**
- Perubahan data transaksional langsung (seluruh modul ini bersifat *read-only* / agregasi dari modul operasional).

---

## 2. Entitas, Relasi & Aturan Data
Modul ini terutama membaca data dari modul operasional melalui query terindeks, **materialized view / tabel ringkasan (`analytics_*`)** yang diperbarui secara berkala agar tetap cepat dan *stateless*.

| Tabel / View Pendukung | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `mv_monthly_site_cost` *(summary/MV)* | `entity_id`, `site_id`, `fiscal_year`, `period_month`, `cost_group`, `budget_amount_idr`, `actual_amount_idr`, `variance_idr`, `variance_pct`, `usable_area_sqm`, `cost_per_sqm_idr`, `refreshed_at` | Ya | Seluruh agregasi finansial dalam **IDR** (`NUMERIC(18,2)`). `cost_per_sqm_idr = actual_amount_idr / usable_area_sqm` (jika luas > 0). |
| `mv_compliance_summary` *(summary/MV)* | `entity_id`, `site_id`, `active_leases`, `expiring_leases`, `expired_leases`, `active_permits`, `expiring_permits`, `expired_permits`, `missing_mandatory_permits`, `has_active_insurance`, `open_high_findings`, `completeness_score`, `refreshed_at` | Ya | Dasar dashboard risiko & kepatuhan serta KPI *expiry* 100% terdaftar. |
| `mv_employee_workload` *(summary/MV)* | `entity_id`, `user_id`, `period_month`, `assigned_sites`, `handled_contracts`, `handled_invoices`, `handled_work_orders`, `completed_inspections`, `pending_approvals`, `outstanding_tasks`, `on_time_completion_pct`, `refreshed_at` | Ya | Dasar *Employee Workload & Performance Dashboard*. |
| `report_export_log` | `id`, `entity_id`, `requested_by`, `report_code`, `filter_params` (jsonb), `export_format`, `row_count`, `created_at` | Ya | Mencatat riwayat ekspor laporan manajemen untuk keamanan & audit. |

---

## 3. Status & *State Machine*
Modul ini bersifat *read-only* dan agregatif, sehingga tidak memiliki *state machine* transaksional. Status yang ditampilkan mengikuti status sumber dari masing-masing modul.

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dashboard, *My Worklist*, dan ekspor laporan **wajib** memfilter data berdasarkan `entity_id` dan `user_site_access` milik pengguna (dilarang membocorkan angka lintas perusahaan tanpa hak akses).
2. **Standar Mata Uang Pelaporan (IDR)**: Seluruh total biaya, *budget vs actual*, dan *cost per sqm* dikonsolidasikan dalam **IDR** menggunakan nilai `*_idr` yang telah tersimpan pada masing-masing transaksi (*multi-currency*).
3. **Rumus Metrik Utama**:
   - **Cost per sqm** = `total actual_amount_idr / usable_area_sqm` (menghindari *division by zero* dengan mengembalikan `null`/N/A bila luas = 0).
   - **Budget Variance (%)** = `(actual_amount_idr - budget_amount_idr) / budget_amount_idr × 100%`.
   - **Anomali Biaya *Site*** = *site* dengan pengeluaran bulan berjalan melebihi ambang tertentu dibanding rata-rata historis 3–6 bulan atau melebihi *budget* (mis. > 115%).
   - **On-Time Completion (%)** = `tugas selesai sebelum/pada due_date ÷ total tugas selesai × 100%`.
4. **Keterbukaan & Privasi Beban Kerja**: *Employee Workload & Performance Dashboard* hanya dapat diakses oleh role manajemen/supervisor/admin sesuai cakupan entitasnya (bukan publik ke sesama staf).
5. **Caching Terpusat**: Cache hasil query dashboard yang berat **wajib** disimpan di **Redis** (dengan TTL pendek, mis. 5–15 menit, key mencakup `entity_id` & cakupan *site*), dilarang cache di memori lokal JVM.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: Tidak ada penghapusan data operasional di modul ini.
- **Aturan & Batasan**: `report_export_log` bersifat *append-only* (tidak dapat diubah/dihapus). File hasil ekspor sementara tidak disimpan di disk lokal (langsung di-*stream* atau menggunakan objek sementara di RustFS dengan TTL).

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - *Refresh* berkala (mis. tiap jam / harian) tabel ringkasan / *materialized view* `mv_monthly_site_cost`, `mv_compliance_summary`, dan `mv_employee_workload`.
  - Pengiriman ringkasan eksekutif (*digest*) mingguan/bulanan (opsional, dikonfigurasi di `reminder_setting`).

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log` / `report_export_log`:
- Setiap aksi **ekspor laporan** (`CSV`/`XLSX`/`PDF`), termasuk parameter filter dan pengguna yang mengekspor.
- Akses ke *Employee Workload & Performance Dashboard* (opsional dicatat bila diperlukan kebijakan internal).

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | My Worklist | Dashboard Operasional | Dashboard Eksekutif & Budget | Workload Dashboard | Export Laporan | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `PROP_MANAGER` / Management | Ya (pribadi) | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `REPORT_VIEWER` / `AUDITOR` | Ya (pribadi) | Ya | Ya | Terbatas | Ya | Entitas ditugaskan |
| `FINANCE_AP` / `FINANCE_MANAGER` | Ya (pribadi) | Keuangan | Ya | — | Ya (Keuangan) | Entitas & *site* ditugaskan |
| `PROP_ASSET` / `LEASE_LEGAL` / `INSURANCE` / `VENDOR_MGR` | Ya (pribadi) | Sesuai domain | Read ringkas | — | Sesuai domain | Entitas & *site* ditugaskan |
| `BRANCH_USER` / `INSPECTOR` | Ya (pribadi) | *Site* sendiri | — | — | — | *Site* ditugaskan |
| `SYS_ADMIN` | Ya (pribadi) | Metadata | — | — | Log Audit | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Tidak ada upload dokumen di modul ini. File ekspor berukuran besar (jika dijalankan asinkron) dapat disimpan sementara di RustFS dengan masa kedaluwarsa otomatis dan diunduh via endpoint terotorisasi.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Dashboard & Worklist:
    - `GET /api/dashboard/executive`
    - `GET /api/dashboard/cost-per-sqm`
    - `GET /api/dashboard/budget-vs-actual`
    - `GET /api/dashboard/space-utilization`
    - `GET /api/dashboard/compliance`
    - `GET /api/dashboard/vendors`
    - `GET /api/dashboard/my-worklist`
    - `GET /api/dashboard/employee-workload`
  - Ekspor: `POST /api/reports/export`.
  - View & JS modular:
    - `views/menus/dashboardExecutive.html` + `js/menus/dashboardExecutive.js`
    - `views/menus/myWorklist.html` + `js/menus/myWorklist.js`
    - `views/menus/employeeWorkload.html` + `js/menus/employeeWorkload.js`
    - `views/menus/reports.html` + `js/menus/reports.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak diekspos secara default (opsional: ringkasan agregasi biaya bulanan *read-only* di `shared-contracts/openapi.yaml` untuk BI/ERP eksternal).
