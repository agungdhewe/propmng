# Modul: Inspeksi Berkala (`inspection`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola seluruh proses **inspeksi berkala terhadap *site*, ruang, dan aset** — mulai dari pembuatan *template* checklist, penjadwalan inspeksi, pelaksanaan & input hasil di lapangan (termasuk foto bukti), pencatatan temuan (*finding*), hingga eskalasi tindak lanjut ke tiket **`maintenance`** atau pembaruan status **`asset`** / **`legal-permit`**.

Mendukung tujuan bisnis utama: **Risk Management & Compliance** (mendeteksi dini kerusakan/ketidaksesuaian K3, keamanan, dan legalitas), **Asset Optimization** (mengetahui kondisi aktual ruang & aset), dan **Audit Trail**.

**In-Scope:**
- Master **Template Checklist Inspeksi (`inspection_template` & `inspection_template_item`)**.
- **Jadwal Inspeksi Berkala (`inspection_schedule`)** per *site* atau per kategori aset.
- Pelaksanaan **Inspeksi (`inspection`)** dan pencatatan **Hasil per Item Checklist (`inspection_result_item`)**.
- Manajemen **Temuan / *Finding* (`inspection_finding`)** beserta tingkat keparahan, batas waktu tindak lanjut, dan eskalasi langsung menjadi `maintenance_request`.
- Lampiran foto bukti inspeksi di lapangan (RustFS).

**Out-of-Scope:**
- Pengerjaan perbaikan & biaya vendor dari temuan inspeksi (dikelola di `maintenance.md`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `inspection_template` | `id`, `entity_id`, `code`, `name`, `target_type`, `description`, `version_no`, `is_active`, `created_at`, `updated_at` | Ya | Unik `(entity_id, code, version_no)`. `target_type`: `SITE`, `SPACE`, `ASSET`. |
| `inspection_template_item` | `id`, `template_id`, `section_name`, `item_order`, `question_text`, `input_type`, `is_mandatory`, `is_photo_required_on_fail`, `weight` | Ya | `input_type`: `PASS_FAIL`, `SCORE_1_5`, `YES_NO`, `TEXT`, `NUMBER`. `weight` `NUMERIC(5,2)`. |
| `inspection_schedule` | `id`, `entity_id`, `site_id`, `asset_id`, `template_id`, `title`, `frequency_type`, `frequency_interval`, `next_due_date`, `last_generated_date`, `assigned_user_id`, `is_active` | Opsional | `frequency_type`: `WEEKLY`, `MONTHLY`, `QUARTERLY`, `SEMI_ANNUAL`, `ANNUAL`. |
| `inspection` | `id`, `entity_id`, `schedule_id`, `site_id`, `space_id`, `asset_id`, `template_id`, `inspection_number`, `scheduled_date`, `inspected_at`, `inspector_user_id`, `overall_score`, `overall_result`, `status`, `summary_notes`, `reviewed_by`, `reviewed_at`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, inspection_number)`. `overall_score` `NUMERIC(5,2)` (0–100). `overall_result`: `PASS`, `PASS_WITH_NOTES`, `FAIL`. |
| `inspection_result_item` | `id`, `entity_id`, `inspection_id`, `template_item_id`, `result_value`, `is_compliant`, `numeric_score`, `notes`, `photo_object_key` | Ya | Unik `(inspection_id, template_item_id)`. Jika `is_photo_required_on_fail = true` dan `is_compliant = false`, foto bukti wajib diunggah. |
| `inspection_finding` | `id`, `entity_id`, `inspection_id`, `result_item_id`, `site_id`, `asset_id`, `severity`, `title`, `description`, `due_date`, `assigned_user_id`, `linked_maintenance_request_id`, `status`, `closed_at`, `resolution_notes`, `created_at`, `updated_at` | Opsional | `severity`: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`. `status`: `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`, `CANCELLED`. |

---

## 3. Status & *State Machine*

### Status Pelaksanaan Inspeksi (`inspection.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `SCHEDULED` | Mulai inspeksi di lapangan | `IN_PROGRESS` | Inspector ditugaskan; dapat menyimpan *draft* bertahap. |
| `IN_PROGRESS` | Selesaikan & kirim hasil | `SUBMITTED` | Semua item wajib terisi; foto wajib pada item `FAIL` terpenuhi; `overall_score` dihitung otomatis. |
| `SUBMITTED` | Minta perbaikan data | `IN_PROGRESS` | Wajib catatan *reviewer*. |
| `SUBMITTED` | Review & Setujui | `COMPLETED` | Memperbarui `asset.last_inspected_at` (bila terkait aset); temuan `OPEN` masuk ke *My Worklist*. |
| `SCHEDULED` / `IN_PROGRESS` | Batal | `CANCELLED` | Wajib alasan. |

### Status Temuan (`inspection_finding.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `OPEN` | Mulai tindak lanjut / buat tiket `maintenance` | `IN_PROGRESS` | Opsional terhubung ke `linked_maintenance_request_id`. |
| `OPEN` / `IN_PROGRESS` | Perbaikan selesai | `RESOLVED` | `resolution_notes` diisi (atau otomatis saat `maintenance_request` selesai). |
| `RESOLVED` | Verifikasi penutupan | `CLOSED` | `closed_at` dicatat. |
| `OPEN` | Batal (bukan temuan valid) | `CANCELLED` | Wajib alasan. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dan mutasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Versioning Template**: Perubahan pada item checklist setelah `inspection_template` pernah dipakai harus dibuat sebagai **versi baru (`version_no + 1`)** agar histori hasil inspeksi lama tetap konsisten.
3. **Validasi Foto Bukti**: Apabila item ditandai `is_photo_required_on_fail = true` dan hasil tidak sesuai (`is_compliant = false`), inspeksi tidak dapat di-`SUBMIT` tanpa unggahan foto bukti.
4. **Pembuatan Temuan & Eskalasi Otomatis**: Setiap item dengan `is_compliant = false` dapat langsung dibuatkan `inspection_finding`, dan temuan `HIGH`/`CRITICAL` dapat dieskalasi menjadi `maintenance_request` dengan satu aksi.
5. **Skor Kepatuhan**: `overall_score` dihitung otomatis dari bobot (`weight`) item yang `is_compliant = true` dibanding total bobot item yang berlaku.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) untuk `inspection`, dan nonaktifkan (`is_active = false`) untuk `inspection_template`/`inspection_schedule`**.
- **Aturan & Batasan**:
  - `inspection` berstatus `SCHEDULED` atau `CANCELLED` tanpa hasil/temuan boleh di-*hard delete*.
  - `inspection` berstatus `SUBMITTED` atau `COMPLETED` serta `inspection_finding` **dilarang *hard delete*** demi kebutuhan audit kepatuhan.
  - `inspection_template` yang sudah pernah dipakai dilarang *hard delete*.
- **Dampak ke Data Terkait**: Menonaktifkan jadwal tidak menghapus histori inspeksi maupun temuan yang masih `OPEN`.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat jadwal inspeksi yang akan jatuh tempo (`scheduled_date`, mis. H-7 dan H-1).
  - Pengingat temuan `OPEN`/`IN_PROGRESS` yang mendekati atau melewati `due_date` — eskalasi ke *My Worklist*.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian membuat `inspection` berstatus `SCHEDULED` dari `inspection_schedule` yang jatuh tempo (anti-duplikasi berbasis `schedule_id` + `due_date`) dan mengirim notifikasi ke `inspector_user_id`.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create/update/versi baru `inspection_template`.
- Perubahan status `inspection` (`SUBMITTED`, `COMPLETED`, `CANCELLED`).
- Create/update/eskalasi/penutupan `inspection_finding` (terutama `HIGH`/`CRITICAL`).

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Kelola Template & Jadwal | Eksekusi Inspeksi | Review / Close | Eskalasi ke Maintenance | Read | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `PROP_ASSET` | Ya | Ya | — | Ya | Ya | Entitas & *site* ditugaskan |
| `INSPECTOR` / `BRANCH_USER` | — | Ya | — | Ajukan | Ya | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `INSURANCE` / `LEASE_LEGAL` | — | — | — | — | Ya | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | — | — | — | Ya | Entitas ditugaskan |

---

## 9. Lampiran / Dokumen (RustFS)
- Foto bukti inspeksi lapangan: `image/jpeg`, `image/png`, `image/webp` (maks. 10 MB per file).
- Disimpan di RustFS (`entities/{entityId}/inspections/{inspectionId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Template: `/api/inspection-templates`.
  - Jadwal: `/api/inspection-schedules`.
  - Inspeksi: `GET/POST /api/inspections`, `GET/PUT/DELETE /api/inspections/{id}`, `POST /api/inspections/{id}/start`, `POST /api/inspections/{id}/submit`, `POST /api/inspections/{id}/review`.
  - Temuan: `GET/POST /api/inspection-findings`, `PATCH /api/inspection-findings/{id}/status`, `POST /api/inspection-findings/{id}/create-maintenance-request`.
  - View & JS modular:
    - `views/menus/inspectionTemplates.html` + `js/menus/inspectionTemplates.js`
    - `views/menus/inspections.html` + `js/menus/inspections.js`
    - `views/menus/inspectionFindings.html` + `js/menus/inspectionFindings.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak diekspos secara default.
