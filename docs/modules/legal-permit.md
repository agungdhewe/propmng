# Modul: Legal & Perizinan (`legal-permit`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola seluruh **dokumen legal properti dan perizinan operasional *site*** — seperti sertifikat tanah/bangunan (SHM, SHGB, Strata Title), akta jual beli, IMB/PBG, SLF, izin domisili, izin operasional cabang, HO/AMDAL/UKL-UPL, izin reklame, izin genset/lift/fire safety, dan dokumen legal terkait lainnya.

Mendukung tujuan bisnis utama: **Risk Management & Compliance** (mencegah izin kedaluwarsa, memastikan dokumen legal tersimpan dengan aman, dan menyediakan *audit trail* untuk pemeriksaan internal maupun eksternal).

**In-Scope:**
- Master **Jenis Dokumen Legal & Perizinan (`legal_doc_type`)** beserta aturan apakah memiliki masa berlaku (`has_expiry`) dan apakah bersifat wajib per tipe *site* (`is_mandatory`).
- Registrasi **Dokumen Legal & Izin (`legal_permit`)** yang terikat ke `entity_id` dan `site_id` (serta opsional `asset_id` untuk izin peralatan seperti genset/lift).
- Riwayat **perpanjangan izin (`legal_permit_renewal`)** dan biaya pengurusan (*multi-currency*).
- Pemantauan masa berlaku & **pengingat kedaluwarsa otomatis**.
- Indikator kelengkapan izin wajib per *site* (*data completeness*).
- Penyimpanan aman file scan/PDF dokumen legal di **RustFS** dengan *versioning*.

**Out-of-Scope:**
- Proses pembayaran biaya izin (dikelola di `invoice-payment.md`).
- Kontrak sewa properti (dikelola di `lease-contract.md`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `legal_doc_type` | `id`, `entity_id`, `code`, `name`, `category`, `has_expiry`, `is_mandatory_for_owned`, `is_mandatory_for_leased`, `default_reminder_days`, `is_active` | Ya | Unik `(entity_id, code)`. `category`: `OWNERSHIP`, `BUILDING_PERMIT`, `OPERATIONAL_PERMIT`, `SAFETY_ENV`, `ADVERTISEMENT`, `EQUIPMENT_PERMIT`, `OTHER`. |
| `legal_permit` | `id`, `entity_id`, `site_id`, `asset_id`, `doc_type_id`, `doc_number`, `title`, `issuing_authority`, `holder_name`, `issue_date`, `expiry_date`, `is_perpetual`, `vendor_id`, `currency_code`, `renewal_cost`, `exchange_rate_to_idr`, `renewal_cost_idr`, `status`, `previous_permit_id`, `pic_user_id`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, doc_type_id, doc_number)`. Jika `is_perpetual = false` dan `has_expiry = true`, `expiry_date` wajib diisi & `expiry_date ≥ issue_date`. Nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)`. |
| `legal_permit_renewal` | `id`, `entity_id`, `permit_id`, `new_permit_id`, `request_date`, `target_completion_date`, `completed_date`, `vendor_id`, `currency_code`, `estimated_cost`, `actual_cost`, `exchange_rate_to_idr`, `actual_cost_idr`, `status`, `notes`, `pic_user_id`, `created_at` | Opsional | `status`: `PLANNED`, `IN_PROCESS`, `SUBMITTED_TO_AUTHORITY`, `COMPLETED`, `CANCELLED`. |
| `legal_document_file` | `id`, `entity_id`, `permit_id`, `version_no`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `checksum_sha256`, `is_current`, `uploaded_by`, `created_at` | Wajib (saat `ACTIVE`) | Disimpan di RustFS. Menyimpan `checksum_sha256` untuk integritas dokumen legal. |

---

## 3. Status & *State Machine*

### Status Dokumen Legal / Izin (`legal_permit.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Aktivasi / Publikasi | `ACTIVE` | Data wajib terisi dan file dokumen terunggah (kecuali izin masih diproses). |
| `ACTIVE` | Mendekati `expiry_date` (sesuai `reminder_setting`) | `EXPIRING_SOON` | Diperbarui otomatis oleh *scheduled job*; muncul di *My Worklist*. |
| `ACTIVE` / `EXPIRING_SOON` | Proses perpanjangan berjalan | `RENEWAL_IN_PROGRESS` | Terhubung ke record `legal_permit_renewal`. |
| `ACTIVE` / `EXPIRING_SOON` / `RENEWAL_IN_PROGRESS` | Izin baru terbit | `RENEWED` | Terhubung ke `legal_permit` baru via `previous_permit_id`. |
| `ACTIVE` / `EXPIRING_SOON` / `RENEWAL_IN_PROGRESS` | Melewati `expiry_date` | `EXPIRED` | Diperbarui otomatis oleh *scheduled job*; memicu notifikasi eskalasi risiko tinggi. |
| `ACTIVE` / `EXPIRING_SOON` | Dicabut oleh otoritas / tidak berlaku | `REVOKED` / `INACTIVE` | Wajib `notes`/alasan & dicatat ke `audit_log`. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh operasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Validasi Masa Berlaku**:
   - Dokumen dengan `is_perpetual = true` (mis. SHM tertentu) tidak masuk pemeriksaan *expiry* dan `expiry_date` boleh kosong.
   - Dokumen berjangka (`is_perpetual = false`) wajib memiliki `expiry_date ≥ issue_date`.
3. **Kontrol Akses Dokumen Legal**: Download file dokumen legal di RustFS hanya melalui *authorized backend endpoint* atau *short-lived presigned URL* setelah validasi RBAC & `entity_id`/`site_id`. Setiap download dokumen sensitif dapat dicatat ke `audit_log`.
4. **Indikator Kelengkapan (*Data Completeness*)**: `site` yang belum memiliki izin wajib (`is_mandatory_for_owned` / `is_mandatory_for_leased`) berstatus `ACTIVE`/`RENEWAL_IN_PROGRESS` akan menurunkan `completeness_score` pada modul `site-space` dan muncul di *My Worklist*.
5. **Multi-Currency Biaya Pengurusan**: Biaya perpanjangan (`renewal_cost`/`actual_cost`) disimpan dengan `currency_code`, kurs, dan ekuivalen IDR menggunakan `BigDecimal` / `NUMERIC(18,2)`.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau status `REVOKED`/`INACTIVE`**.
- **Aturan & Batasan**:
  - Record berstatus `DRAFT` yang **belum memiliki referensi** perpanjangan/invoice boleh di-*hard delete*.
  - Dokumen yang pernah `ACTIVE`, `EXPIRING_SOON`, `RENEWED`, `EXPIRED`, atau `REVOKED` **dilarang *hard delete*** demi kepatuhan hukum & audit.
  - File di `legal_document_file` menggunakan *versioning* (`is_current = false` untuk versi lama); tidak boleh ditimpa tanpa jejak.
- **Dampak ke Data Terkait**: Dokumen lama tetap dapat dilihat melalui riwayat `previous_permit_id` pada izin terbaru.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat **kedaluwarsa perizinan** dapat dikonfigurasi per entitas/modul (dan override per `legal_doc_type.default_reminder_days`, mis. `[90, 60, 30, 7]`).
  - Eskalasi otomatis bila izin sudah `EXPIRED` namun masih berstatus wajib untuk `site` aktif.
- **Penerima Notifikasi**: `LEASE_LEGAL`, `INSURANCE` (bila berdampak ke kepatuhan/asuransi), `pic_user_id`, dan manajemen untuk status `EXPIRED`.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian memeriksa `expiry_date`, memperbarui status `ACTIVE` → `EXPIRING_SOON` → `EXPIRED`, dan mengirim notifikasi.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `legal_permit`.
- Perubahan `expiry_date`, `doc_number`, `status` (terutama `EXPIRED`, `REVOKED`, `RENEWED`), atau `renewal_cost`.
- Upload versi baru file `legal_document_file` dan download dokumen legal sensitif.
- Create/update/penyelesaian `legal_permit_renewal`.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update | Perpanjangan | Download Dokumen | Delete (*soft*) | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `LEASE_LEGAL` | Ya | Ya | Ya | Ya | Ya | Ya (*draft*/ajukan) | Entitas & *site* ditugaskan |
| `INSURANCE` | — | Ya | — | — | Ya | — | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `PROP_ASSET` | — | Ya (metadata) | — | — | Terbatas | — | Entitas & *site* ditugaskan |
| `FINANCE_AP` | — | Ya (biaya) | — | — | — | — | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | Ya | — | — | `AUDITOR`: Ya | — | Entitas ditugaskan |
| `SYS_ADMIN` | — | Ya (metadata) | — | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- File scan dokumen legal/izin: `application/pdf`, `image/jpeg`, `image/png` (maks. 25 MB per file).
- Disimpan di RustFS (`entities/{entityId}/legal/{permitId}/v{version}_{uuid}.{ext}`) dengan validasi tipe MIME, ukuran, dan pencatatan `checksum_sha256`.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Jenis Dokumen: `/api/legal-doc-types`.
  - Dokumen Legal & Izin: `GET/POST /api/legal-permits`, `GET/PUT/DELETE /api/legal-permits/{id}`, `PATCH /api/legal-permits/{id}/status`, `POST /api/legal-permits/{id}/renew`.
  - Perpanjangan: `/api/legal-permits/{permitId}/renewals`.
  - File & Versi: `GET/POST /api/legal-permits/{permitId}/files`, `GET /api/legal-permits/{permitId}/files/{fileId}/download`.
  - View & JS modular:
    - `views/menus/legalDocTypes.html` + `js/menus/legalDocTypes.js`
    - `views/menus/legalPermits.html` + `js/menus/legalPermits.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak diekspos secara default demi kerahasiaan dokumen legal (dapat ditambahkan ringkasan status kepatuhan *read-only* bila diperlukan di `shared-contracts/openapi.yaml`).
