# Modul: Budgeting (`budget`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola **perencanaan anggaran (*budget*) properti** per entitas perusahaan (*multi-entity*), per *site* (atau tingkat entitas/*head office*), per periode (tahunan/bulanan), dan per kategori biaya (sewa, *maintenance*, perizinan, asuransi, operasional, dll.) sebagai dasar perbandingan ***budget vs actual*** secara terpusat.

Mendukung tujuan bisnis utama: **Financial Control & Transparency** (perbandingan *budget vs actual* secara terpusat dan deteksi dini pembengkakan biaya) serta **Management Decision Support**.

**In-Scope:**
- Master **Kategori Biaya Properti (`cost_category`)**.
- Penyusunan **Header Budget (`budget`)** tahunan per entitas dengan *approval workflow* (SoD) dan *versioning*/revisi.
- Rincian **Alokasi Budget (`budget_line`)** per `site_id` (opsional `null` untuk anggaran terpusat), `cost_category_id`, dan bulan/periode (`period_month`).
- **Revisi / Pergeseran Budget (`budget_revision`)** dengan jejak audit lengkap (*append-only* untuk versi yang sudah disetujui).
- Dukungan **multi-currency** (mata uang asli alokasi, kurs rencana, dan ekuivalen **IDR** sebagai mata uang pelaporan utama).
- Peringatan otomatis apabila realisasi (*actual*) mendekati atau melampaui anggaran.

**Out-of-Scope:**
- Pencatatan realisasi invoice/pembayaran (dikelola di `invoice-payment.md`; modul ini membaca agregasinya).
- Akuntansi jurnal umum (ERP).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `cost_category` | `id`, `entity_id`, `code`, `name`, `parent_id`, `cost_group`, `is_active` | Ya | Unik `(entity_id, code)`. `cost_group`: `LEASE`, `MAINTENANCE`, `LEGAL_PERMIT`, `INSURANCE`, `UTILITY`, `TAX`, `CAPEX`, `OPERATIONAL`, `OTHER`. |
| `budget` | `id`, `entity_id`, `budget_code`, `fiscal_year`, `version_no`, `title`, `currency_code`, `total_amount_idr`, `status`, `submitted_by`, `approved_by`, `approved_at`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, fiscal_year, version_no)`. Nominal `NUMERIC(18,2)` (≥ 0). |
| `budget_line` | `id`, `entity_id`, `budget_id`, `site_id`, `cost_category_id`, `period_month`, `currency_code`, `budget_amount`, `exchange_rate_to_idr`, `budget_amount_idr`, `notes` | Ya | `period_month`: 1–12. Unik `(budget_id, COALESCE(site_id, nil), cost_category_id, period_month)`. Nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)`. |
| `budget_revision` | `id`, `entity_id`, `budget_id`, `revision_number`, `revision_type`, `reason`, `delta_amount_idr`, `status`, `submitted_by`, `approved_by`, `approved_at`, `created_at` | Opsional | Unik `(budget_id, revision_number)`. `revision_type`: `INCREASE`, `DECREASE`, `REALLOCATION`. |
| `budget_revision_item` | `id`, `revision_id`, `budget_line_id`, `site_id`, `cost_category_id`, `period_month`, `old_amount_idr`, `new_amount_idr`, `change_amount_idr` | Ya | Mencatat selisih setiap baris anggaran yang direvisi. |

---

## 3. Status & *State Machine*

### Status Budget (`budget.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan persetujuan | `PENDING_APPROVAL` | Minimal 1 `budget_line` terisi; total > 0. |
| `PENDING_APPROVAL` | Tolak / Revisi | `DRAFT` | Wajib alasan. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `APPROVED` | Wajib SoD (`submitted_by != approved_by`); menjadi acuan aktif *budget vs actual*. |
| `APPROVED` | Digantikan oleh versi baru | `SUPERSEDED` | Terjadi saat versi `version_no` lebih tinggi disetujui. |
| `APPROVED` | Tutup tahun buku | `CLOSED` | Tidak dapat direvisi lagi; hanya *read-only*. |
| `DRAFT` | Batal | `CANCELLED` | Wajib alasan. |

### Status Revisi Budget (`budget_revision.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan persetujuan | `PENDING_APPROVAL` | `reason` wajib diisi; untuk `REALLOCATION`, total `change_amount_idr` = 0. |
| `PENDING_APPROVAL` | Tolak | `REJECTED` | Wajib alasan. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `APPROVED` | Wajib SoD; nilai `budget_line` & `budget.total_amount_idr` diperbarui secara atomik dalam satu transaksi DB. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dan mutasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Satu Budget Aktif per Tahun Fiskal**: Dalam satu `entity_id` dan `fiscal_year`, hanya **satu** `budget` yang boleh berstatus `APPROVED` pada waktu yang sama.
3. **Konsistensi Multi-Currency**:
   - Seluruh perbandingan ***budget vs actual*** lintas mata uang dilakukan dalam mata uang utama **IDR** (`budget_amount_idr` vs `actual_amount_idr`).
   - Wajib menggunakan `BigDecimal` / `NUMERIC(18,2)` untuk nominal dan `NUMERIC(20,6)` untuk kurs.
4. **Reallocation Balance**: Untuk `budget_revision` bertipe `REALLOCATION`, jumlah penambahan harus sama dengan jumlah pengurangan (`SUM(change_amount_idr) = 0`).
5. **Segregation of Duties (SoD)**: `submitted_by` tidak boleh sama dengan `approved_by` pada `budget` maupun `budget_revision`.
6. **Ambang Batas Peringatan (*Over-Budget Warning*)**: Sistem mendukung ambang peringatan (mis. 80% = *warning*, ≥ 100% = *over-budget*) ketika invoice/*work order* dibandingkan terhadap `budget_line` terkait.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau status `CANCELLED`/`SUPERSEDED`**.
- **Aturan & Batasan**:
  - `budget` berstatus `DRAFT` atau `CANCELLED` yang **belum pernah disetujui** boleh di-*hard delete*.
  - `budget` berstatus `APPROVED`, `SUPERSEDED`, atau `CLOSED` serta `budget_revision` yang sudah `APPROVED` **dilarang *hard delete*** demi kebutuhan audit.
  - `cost_category` dinonaktifkan dengan `is_active = false` jika sudah digunakan pada budget/invoice.
- **Dampak ke Data Terkait**: Perubahan anggaran setelah `APPROVED` hanya boleh dilakukan melalui `budget_revision` agar *baseline* awal tetap dapat ditelusuri.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Peringatan **utilisasi anggaran mendekati batas** (mis. 80% dan 100% per kategori/*site*).
  - Pengingat penyusunan anggaran tahun buku berikutnya (mis. H-60 sebelum akhir tahun fiskal).
- **Penerima Notifikasi**: `FINANCE_AP`, `PROP_MANAGER`, dan PIC `site` terkait.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Evaluasi berkala realisasi *budget vs actual* dan pengiriman notifikasi *threshold alert*.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `budget`.
- Pengajuan, *approval*, penolakan, penutupan, dan penggantian (`SUPERSEDED`) `budget`.
- Create, *approval*, dan penolakan `budget_revision` beserta rincian perubahan nominal.
- Perubahan `cost_category`.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Kelola Kategori | Susun Budget | Ajukan Revisi | Approve Budget/Revisi | Read / Analisis | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `FINANCE_AP` / Finance | Ya | Ya | Ya | — | Ya | Entitas ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya (SoD) | Ya | Entitas ditugaskan |
| `PROP_ASSET` / `LEASE_LEGAL` / `INSURANCE` | — | Usulan | — | — | Read (kategori/site) | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | — | — | — | Ya | Entitas ditugaskan |
| `SYS_ADMIN` | Ya | — | — | — | Read | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Opsional: file pendukung persetujuan anggaran/revisi (`application/pdf`, `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, maks. 15 MB) di RustFS.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Kategori Biaya: `/api/cost-categories`.
  - Budget: `GET/POST /api/budgets`, `GET/PUT/DELETE /api/budgets/{id}`, `POST /api/budgets/{id}/submit`, `POST /api/budgets/{id}/approve`, `POST /api/budgets/{id}/reject`, `POST /api/budgets/{id}/close`.
  - Revisi: `GET/POST /api/budgets/{budgetId}/revisions`, `POST /api/budget-revisions/{revisionId}/approve`, `POST /api/budget-revisions/{revisionId}/reject`.
  - Perbandingan: `GET /api/budgets/{id}/vs-actual`.
  - View & JS modular:
    - `views/menus/costCategories.html` + `js/menus/costCategories.js`
    - `views/menus/budgets.html` + `js/menus/budgets.js`
    - `views/menus/budgetRevisions.html` + `js/menus/budgetRevisions.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Opsional: endpoint sinkronisasi budget dari ERP sesuai `shared-contracts/openapi.yaml`.
