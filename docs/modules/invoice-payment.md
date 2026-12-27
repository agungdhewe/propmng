# Modul: Invoice & Pembayaran (`invoice-payment`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola seluruh **tagihan (invoice) vendor/*landlord* dan realisasi pembayarannya** — baik yang berasal dari **kontrak sewa (`lease-contract`)**, **perizinan (`legal-permit`)**, **asuransi (`insurance`)**, ***work order* (`maintenance`)**, maupun biaya operasional/utilitas/pajak properti lainnya — lengkap dengan **validasi anti-duplikasi invoice**, ***workflow approval* (SoD)**, penjadwalan pembayaran, pencatatan pembayaran parsial/penuh, dukungan ***multi-currency***, dan mekanisme **void** dengan *audit trail* penuh.

Mendukung tujuan bisnis utama: **Efisiensi Biaya Operasional** (mencegah pembayaran ganda & denda keterlambatan), **Financial Control & Transparency** (realisasi *budget vs actual*, *cost per sqm*, *payment schedule*), dan **Risk & Compliance**.

**In-Scope:**
- Pencatatan **Invoice (`invoice`)** beserta **Rincian Item (`invoice_line`)** yang terikat ke `site_id` & `cost_category_id` (dan opsional `ref_module` / `ref_id`).
- **Anti-duplikasi invoice** di level database dan aplikasi.
- Dukungan **multi-currency** (mata uang asli invoice, nominal asli, kurs konversi, nominal ekuivalen **IDR**).
- ***Workflow approval*** terdokumentasi dengan *Segregation of Duties* (SoD).
- Pencatatan **Pembayaran (`payment`)** (penuh maupun parsial) beserta **kunci idempotensi** agar tidak terjadi pembayaran ganda.
- Pencatatan **void** invoice atau pembayaran (dilarang *hard delete* setelah disetujui/dibayar).
- Lampiran faktur/invoice vendor, faktur pajak, dan bukti transfer di RustFS.

**Out-of-Scope:**
- Pembukuan jurnal umum / rekonsiliasi bank otomatis penuh (di ERP; dapat disinkronkan via `openapi`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `invoice` | `id`, `entity_id`, `vendor_id`, `invoice_number`, `invoice_date`, `due_date`, `currency_code`, `subtotal_amount`, `tax_amount`, `withholding_tax_amount`, `late_fee_amount`, `total_amount`, `net_payable_amount`, `exchange_rate_to_idr`, `total_amount_idr`, `paid_amount`, `outstanding_amount`, `payment_status`, `status`, `ref_module`, `ref_id`, `description`, `submitted_by`, `approved_by`, `approved_at`, `void_reason`, `voided_by`, `voided_at`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | **Anti-duplikasi**: `UNIQUE (entity_id, vendor_id, LOWER(TRIM(invoice_number))) WHERE is_deleted = false AND status <> 'VOID'`. `due_date ≥ invoice_date`. Semua nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)` (> 0). |
| `invoice_line` | `id`, `entity_id`, `invoice_id`, `site_id`, `cost_category_id`, `description`, `quantity`, `unit_price`, `line_amount`, `line_amount_idr`, `ref_schedule_id` | Ya | Minimal 1 baris per invoice. `SUM(line_amount) = invoice.subtotal_amount`. |
| `payment` | `id`, `entity_id`, `invoice_id`, `payment_number`, `idempotency_key`, `payment_date`, `payment_method`, `bank_account_id`, `reference_number`, `currency_code`, `amount`, `exchange_rate_to_idr`, `amount_idr`, `status`, `notes`, `paid_by`, `approved_by`, `approved_at`, `void_reason`, `voided_by`, `voided_at`, `created_at` | Opsional | **Anti-double-payment**: `UNIQUE (entity_id, idempotency_key)` & `UNIQUE (entity_id, payment_number)`. `amount > 0`. `payment_method`: `BANK_TRANSFER`, `GIRO`, `VIRTUAL_ACCOUNT`, `CASH`, `OTHER`. |
| `invoice_attachment` | `id`, `entity_id`, `invoice_id`, `payment_id`, `attachment_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `attachment_type`: `VENDOR_INVOICE`, `TAX_INVOICE`, `PAYMENT_PROOF`, `RECEIPT`, `SUPPORTING_DOC`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Invoice (`invoice.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan persetujuan | `PENDING_APPROVAL` | Minimal 1 `invoice_line`; total valid; tidak duplikat; referensi kontrak/WO valid (bila ada). |
| `PENDING_APPROVAL` | Tolak / Minta revisi | `DRAFT` | Wajib alasan. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `APPROVED` | Wajib SoD (`submitted_by != approved_by`); masuk *payment schedule*; realisasi masuk ke *budget vs actual*. |
| `APPROVED` | Pembayaran sebagian tercatat | `PARTIALLY_PAID` | `0 < paid_amount < net_payable_amount`. |
| `APPROVED` / `PARTIALLY_PAID` | Pembayaran lunas tercatat | `PAID` | `paid_amount = net_payable_amount` (`outstanding_amount = 0`); memperbarui `lease_schedule.status = 'PAID'` (bila terkait). |
| `APPROVED` | Void invoice | `VOID` | Wajib `void_reason` & *approval* (SoD); tidak boleh jika masih ada `payment` berstatus `POSTED` (void pembayaran dulu). |
| `DRAFT` | Batal | `CANCELLED` | Wajib alasan. |

### Status Pembayaran (`payment.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Proses / Posting pembayaran | `POSTED` | Validasi `amount ≤ invoice.outstanding_amount` dalam transaksi DB (row lock `SELECT ... FOR UPDATE` pada `invoice`). |
| `POSTED` | Void pembayaran | `VOID` | Wajib `void_reason`, *approval* (SoD), & *audit trail*. Otomatis mengembalikan `invoice.paid_amount`, `outstanding_amount`, dan status `invoice`. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dan mutasi wajib memvalidasi `entity_id` dan hak akses `user_site_access` pada `invoice_line`.
2. **Anti-Duplikasi Invoice & Pembayaran**:
   - Invoice duplikat (kombinasi `entity_id`, `vendor_id`, dan `invoice_number` setelah *trim & lowercase*) ditolak oleh *unique partial index* PostgreSQL.
   - Proses pencatatan `payment` wajib menyertakan `idempotency_key` dan menggunakan *pessimistic lock* (`FOR UPDATE`) pada baris `invoice` di dalam transaksi DB untuk mencegah *race condition* / pembayaran ganda.
3. **Presisi Finansial & Multi-Currency**:
   - Semua nominal wajib `BigDecimal` / `NUMERIC(18,2)`; kurs `NUMERIC(20,6)`.
   - `net_payable_amount = subtotal_amount + tax_amount + late_fee_amount - withholding_tax_amount`.
   - `total_amount_idr = total_amount × exchange_rate_to_idr`.
   - Pembayaran lintas mata uang terhadap invoice wajib menyimpan `currency_code`, `exchange_rate_to_idr`, dan `amount_idr` pada tabel `payment` (selisih kurs dapat dianalisis di laporan keuangan/ERP).
4. **Pengecekan Budget (*Budget vs Actual*)**: Saat invoice diajukan/disetujui, sistem memeriksa sisa anggaran pada `budget_line` (`entity_id`, `site_id`, `cost_category_id`, bulan `invoice_date`) dan menampilkan peringatan bila mendekati/melebihi 100%.
5. **Keterkaitan Sumber Tagihan**: Jika `ref_module = 'LEASE'` dan `ref_id` mengarah ke `lease_schedule`, status jadwal otomatis berubah menjadi `INVOICED` saat invoice disetujui dan `PAID` saat lunas.
6. **Segregation of Duties (SoD)**:
   - `submitted_by != approved_by` untuk *approval* invoice maupun *void*.
   - Dianjurkan pembuat invoice berbeda dari pelaksana/approver pembayaran.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Void* (`status = 'VOID'`) & *Soft delete* (`is_deleted = true`, `deleted_at`)**.
- **Aturan & Batasan**:
  - Invoice berstatus `DRAFT` atau `CANCELLED` yang **belum pernah disetujui** dan belum memiliki pembayaran boleh di-*hard delete*.
  - Invoice berstatus `APPROVED`, `PARTIALLY_PAID`, `PAID`, atau `VOID` **dilarang *hard delete*** demi integritas keuangan dan audit.
  - Pembayaran berstatus `POSTED` atau `VOID` **dilarang *hard delete***.
- **Dampak ke Data Terkait**: Melakukan *void* pembayaran otomatis menghitung ulang `paid_amount`, `outstanding_amount`, dan status `invoice` (serta mengembalikan status `lease_schedule` jika sebelumnya `PAID`).

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat **jatuh tempo invoice** (`due_date`, mis. H-14, H-7, H-3, H-1) untuk mencegah denda keterlambatan.
  - Eskalasi invoice `OVERDUE` (`due_date < today` dan `outstanding_amount > 0`) — masuk ke *My Worklist*.
  - Pengingat invoice tertahan di `PENDING_APPROVAL` melebihi SLA.
- **Penerima Notifikasi**: `FINANCE_AP`, `PROP_MANAGER`/Approver, dan `pic_user_id`.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian memeriksa invoice akan jatuh tempo & *overdue*, lalu mengirim notifikasi.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log` (termasuk nilai sebelum & sesudah serta alasan):
- Create, update, *soft delete*, dan *hard delete* invoice.
- Perubahan nominal, `due_date`, pajak, `late_fee_amount`, `vendor_id`, atau kurs.
- Pengajuan, *approval*, penolakan, dan ***void* invoice** (**operasi sensitif**).
- Posting dan ***void* pembayaran** (**operasi sensitif**).
- Upload atau penghapusan bukti pembayaran.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create Invoice | Read | Approve Invoice | Catat Payment | Void Invoice/Payment | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `FINANCE_AP` | Ya | Ya | — | Ya (SoD) | Ajukan | Entitas & *site* ditugaskan |
| `FINANCE_MANAGER` / Approver | Ya | Ya | Ya (SoD) | Ya | Ya (SoD) | Entitas ditugaskan |
| `PROP_ASSET` / `LEASE_LEGAL` / `INSURANCE` | Ajukan (sumbernya) | Ya (sumbernya) | — | — | — | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | Ya | — | — | — | Entitas ditugaskan |
| `SYS_ADMIN` | — | Ya (metadata) | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Invoice vendor, faktur pajak, bukti transfer, kuitansi: `application/pdf`, `image/jpeg`, `image/png`, `image/webp` (maks. 15 MB per file).
- Disimpan di RustFS (`entities/{entityId}/invoices/{invoiceId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Invoice: `GET/POST /api/invoices`, `GET/PUT/DELETE /api/invoices/{id}`, `POST /api/invoices/{id}/submit`, `POST /api/invoices/{id}/approve`, `POST /api/invoices/{id}/reject`, `POST /api/invoices/{id}/void`.
  - Pembayaran: `GET/POST /api/invoices/{invoiceId}/payments`, `POST /api/payments/{paymentId}/void`.
  - Jadwal & Overdue: `GET /api/payments/schedule`, `GET /api/invoices/overdue`.
  - Lampiran: `/api/invoices/{invoiceId}/attachments`.
  - View & JS modular:
    - `views/menus/invoices.html` + `js/menus/invoices.js`
    - `views/menus/payments.html` + `js/menus/payments.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Sinkronisasi invoice ter-approve dan status pembayaran ke/dari ERP sesuai `shared-contracts/openapi.yaml` (wajib mendukung `idempotency_key` dan autentikasi API-to-API).
