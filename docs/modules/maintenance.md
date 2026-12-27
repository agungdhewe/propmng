# Modul: Maintenance & Work Order (`maintenance`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola aktivitas **pemeliharaan *site* dan aset** — baik perbaikan reaktif (**`CORRECTIVE`** / tiket kerusakan), pemeliharaan terjadwal (**`PREVENTIVE`**), maupun tindak lanjut dari temuan **inspeksi berkala** — melalui penerbitan ***work order*** kepada vendor atau teknisi internal, pengendalian estimasi vs realisasi biaya (*multi-currency*), dan bukti pengerjaan.

Mendukung tujuan bisnis utama: **Efisiensi Biaya Operasional** (mengoptimalkan biaya *maintenance* & mengurangi kerusakan berulang), **Financial Control** (estimasi vs realisasi biaya), dan **Asset Optimization** (menjaga kondisi & umur aset).

**In-Scope:**
- **Tiket Kerusakan / Permintaan Perbaikan (`maintenance_request`)** dari cabang/*site* atau hasil eskalasi modul `inspection`.
- **Jadwal *Preventive Maintenance* (`maintenance_schedule`)** berulang untuk *site* atau aset.
- ***Work Order* (`work_order`)** ke vendor atau tim internal dengan estimasi biaya, realisasi biaya (*multi-currency*), target SLA, dan *approval* (SoD).
- Lampiran foto sebelum/sesudah pengerjaan, penawaran harga, dan berita acara selesai (RustFS).

**Out-of-Scope:**
- Pencatatan pembayaran invoice vendor (dikelola di `invoice-payment.md`).
- Pengelolaan inventaris suku cadang/gudang (*inventory sparepart* detail).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `maintenance_schedule` | `id`, `entity_id`, `site_id`, `asset_id`, `title`, `description`, `frequency_type`, `frequency_interval`, `next_due_date`, `last_generated_date`, `default_vendor_id`, `currency_code`, `estimated_cost`, `pic_user_id`, `is_active` | Opsional | `frequency_type`: `WEEKLY`, `MONTHLY`, `QUARTERLY`, `SEMI_ANNUAL`, `ANNUAL`. Nominal `NUMERIC(18,2)` (≥ 0). |
| `maintenance_request` | `id`, `entity_id`, `site_id`, `space_id`, `asset_id`, `request_number`, `request_type`, `source_type`, `source_inspection_finding_id`, `priority`, `title`, `description`, `reported_by`, `reported_at`, `target_due_date`, `status`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, request_number)`. `request_type`: `CORRECTIVE`, `PREVENTIVE`, `IMPROVEMENT`. `source_type`: `MANUAL`, `SCHEDULE`, `INSPECTION`. `priority`: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`. |
| `work_order` | `id`, `entity_id`, `request_id`, `site_id`, `asset_id`, `wo_number`, `execution_type`, `vendor_id`, `title`, `scope_of_work`, `scheduled_start_date`, `scheduled_end_date`, `actual_start_at`, `actual_completed_at`, `currency_code`, `estimated_cost`, `actual_cost`, `exchange_rate_to_idr`, `estimated_cost_idr`, `actual_cost_idr`, `status`, `submitted_by`, `approved_by`, `approved_at`, `verified_by`, `verified_at`, `completion_notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, wo_number)`. `execution_type`: `VENDOR`, `INTERNAL`. Jika `VENDOR`, `vendor_id` wajib diisi dan berstatus `ACTIVE`. Nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)`. |
| `maintenance_attachment` | `id`, `entity_id`, `request_id`, `work_order_id`, `attachment_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `attachment_type`: `ISSUE_PHOTO`, `QUOTATION`, `BEFORE_PHOTO`, `AFTER_PHOTO`, `COMPLETION_BAST`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Tiket (`maintenance_request.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `OPEN` | Mulai penanganan / buat WO | `IN_PROGRESS` | Terhubung ke minimal 1 `work_order`. |
| `IN_PROGRESS` | Seluruh WO selesai & diverifikasi | `COMPLETED` | Jika berasal dari `inspection`, status temuan terkait dapat ditandai selesai. |
| `OPEN` / `IN_PROGRESS` | Ditunda | `ON_HOLD` | Wajib alasan. |
| `ON_HOLD` | Lanjutkan | `IN_PROGRESS` | — |
| `OPEN` / `ON_HOLD` | Batal | `CANCELLED` | Wajib alasan. |

### Status Work Order (`work_order.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan *approval* | `PENDING_APPROVAL` | `scope_of_work`, `estimated_cost`, dan `vendor_id` (jika `VENDOR`) terisi. |
| `PENDING_APPROVAL` | Tolak / Revisi | `DRAFT` | Wajib alasan. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `APPROVED` | Wajib SoD (`submitted_by != approved_by`). |
| `APPROVED` | Mulai pengerjaan | `IN_PROGRESS` | `actual_start_at` dicatat; status aset terkait (bila ada) dapat menjadi `UNDER_MAINTENANCE`. |
| `IN_PROGRESS` | Selesai dikerjakan (menunggu cek) | `WORK_DONE` | `actual_completed_at`, `actual_cost`, dan foto bukti (`AFTER_PHOTO`/BAST) direkomendasikan terunggah. |
| `WORK_DONE` | Verifikasi hasil pekerjaan | `COMPLETED` | `verified_by` & `verified_at` dicatat; aset terkait kembali ke `ACTIVE` dan kondisi diperbarui; siap ditagih di `invoice-payment`. |
| `DRAFT` / `APPROVED` | Batal | `CANCELLED` | Wajib alasan & *approval* (bila sudah `APPROVED`). |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dan mutasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Validasi Vendor**: `vendor_id` pada `work_order` baru harus berstatus `ACTIVE` (tidak `SUSPENDED`/`BLACKLISTED`).
3. **Kontrol Estimasi vs Realisasi Biaya (*Multi-Currency*)**:
   - `estimated_cost_idr` dan `actual_cost_idr` dihitung dengan `BigDecimal` (`NUMERIC(18,2)`).
   - Jika `actual_cost` melebihi `estimated_cost` melewati batas toleransi (mis. > 10%), sistem menandai *variance warning* dan wajib menyertakan catatan/persetujuan ulang.
4. **Integrasi Harga Vendor**: Setelah `work_order` berstatus `COMPLETED`, biaya layanan dapat dicatat ke `vendor_price_history` untuk memantau tren kenaikan harga vendor.
5. **Segregation of Duties (SoD)**: `submitted_by` tidak boleh sama dengan `approved_by` pada `work_order`.
6. **Keterkaitan Temuan Inspeksi**: Tiket yang berasal dari temuan modul `inspection` (`source_inspection_finding_id`) otomatis memperbarui status tindak lanjut temuan saat tiket selesai.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau status `CANCELLED`**.
- **Aturan & Batasan**:
  - `maintenance_request` berstatus `OPEN` tanpa `work_order` dan `work_order` berstatus `DRAFT` tanpa referensi invoice boleh di-*hard delete*.
  - `work_order` yang pernah `APPROVED`, `IN_PROGRESS`, `WORK_DONE`, `COMPLETED`, atau sudah dirujuk invoice **dilarang *hard delete***.
  - `maintenance_schedule` dinonaktifkan dengan `is_active = false`.
- **Dampak ke Data Terkait**: *Work order* `CANCELLED` tidak menghalangi penutupan *site* maupun penagihan lain, namun histori tetap disimpan untuk analisis operasional.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat jadwal *preventive maintenance* (`next_due_date`, mis. H-7 dan H-1).
  - Peringatan tiket/*work order* melewati SLA (`target_due_date` / `scheduled_end_date`) — masuk *My Worklist*.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian membuat `maintenance_request` otomatis dari `maintenance_schedule` yang jatuh tempo (dengan proteksi anti-duplikasi berbasis `schedule_id` + `due_date`) dan mengirim notifikasi.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `maintenance_request` / `work_order`.
- Perubahan `estimated_cost`, `actual_cost`, `vendor_id`, atau mata uang/kurs pada `work_order`.
- *Approval*, penolakan, pembatalan, dan verifikasi penyelesaian `work_order`.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Lapor Tiket | Kelola WO | Approve WO | Verifikasi Selesai | Jadwal PM | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `PROP_ASSET` | Ya | Ya | — | Ya | Ya | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya (SoD) | Ya | Ya | Entitas ditugaskan |
| `BRANCH_USER` (PIC Site) | Ya | Read | — | Konfirmasi | Read | *Site* ditugaskan |
| `VENDOR_MGR` | — | Read | — | — | Read | Entitas ditugaskan |
| `FINANCE_AP` | — | Read (biaya) | — | — | — | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | Read | — | — | Read | Entitas ditugaskan |

---

## 9. Lampiran / Dokumen (RustFS)
- Foto kerusakan, penawaran vendor, foto sebelum/sesudah, berita acara penyelesaian: `image/jpeg`, `image/png`, `image/webp`, `application/pdf` (maks. 15 MB per file).
- Disimpan di RustFS (`entities/{entityId}/maintenance/{woId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Jadwal PM: `/api/maintenance-schedules`.
  - Tiket: `GET/POST /api/maintenance-requests`, `GET/PUT/DELETE /api/maintenance-requests/{id}`, `PATCH /api/maintenance-requests/{id}/status`.
  - Work Order: `GET/POST /api/work-orders`, `GET/PUT/DELETE /api/work-orders/{id}`, `POST /api/work-orders/{id}/submit`, `POST /api/work-orders/{id}/approve`, `POST /api/work-orders/{id}/start`, `POST /api/work-orders/{id}/done`, `POST /api/work-orders/{id}/verify`, `POST /api/work-orders/{id}/cancel`.
  - Lampiran: `/api/work-orders/{woId}/attachments`.
  - View & JS modular:
    - `views/menus/maintenanceRequests.html` + `js/menus/maintenanceRequests.js`
    - `views/menus/workOrders.html` + `js/menus/workOrders.js`
    - `views/menus/maintenanceSchedules.html` + `js/menus/maintenanceSchedules.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak diekspos secara default (opsional: integrasi status tiket/WO ke sistem helpdesk internal via `shared-contracts/openapi.yaml`).
