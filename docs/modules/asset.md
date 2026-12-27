# Modul: Aset Site (`asset`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola inventaris seluruh **aset fisik yang berhubungan dengan *site*** — seperti AC, genset, lift, CCTV, APAR, panel listrik, perangkat keamanan, furnitur gedung, dan peralatan operasional cabang — beserta nilai perolehan (*multi-currency*), lokasi ruang, kondisi, riwayat mutasi/relokasi, masa garansi, dan jadwal pemeliharaan.

Mendukung tujuan bisnis utama: **Asset Optimization**, **Risk & Compliance** (keselamatan, asuransi aset, audit inventaris), dan **Financial Control**.

**In-Scope:**
- Master **Kategori Aset** (`asset_category`).
- Registrasi **Aset Site** (`asset`) yang terikat ke `entity_id`, `site_id`, dan opsional `space_id`.
- Dukungan **multi-currency** untuk nilai perolehan (mata uang asli, nominal asli, kurs, dan ekuivalen IDR).
- **Riwayat mutasi/relokasi** aset antar-ruang atau antar-*site* (`asset_movement`).
- Status kondisi & siklus hidup aset (`ACTIVE`, `UNDER_MAINTENANCE`, `IDLE`, `DISPOSED`, dll.).
- Pelacakan masa **garansi** dan jadwal servis/inspeksi dasar.
- Foto aset, faktur pembelian, dan kartu garansi (RustFS).

**Out-of-Scope:**
- Perhitungan penyusutan akuntansi fiskal/komersial penuh (umumnya di ERP/akuntansi; dapat disinkronkan via `openapi`).
- Proses perbaikan/*work order* detail (diatur di `maintenance.md`).
- Detail polis asuransi (diatur di `insurance.md`, namun mereferensikan `asset_id`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `asset_category` | `id`, `entity_id`, `code`, `name`, `description`, `default_useful_life_months`, `is_active` | Ya | Unik `(entity_id, code)`. Misal: `HVAC`, `GENSET`, `ELEVATOR`, `SECURITY`, `FIRE_SAFETY`, `FURNITURE`, `ELECTRICAL`. |
| `asset` | `id`, `entity_id`, `site_id`, `floor_id`, `space_id`, `category_id`, `asset_tag`, `serial_number`, `name`, `brand`, `model`, `acquisition_date`, `vendor_id`, `currency_code`, `acquisition_cost`, `exchange_rate_to_idr`, `acquisition_cost_idr`, `warranty_expiry_date`, `condition`, `status`, `pic_user_id`, `last_inspected_at`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, asset_tag)`. Nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)` (> 0). `condition`: `GOOD`, `MINOR_DAMAGE`, `MAJOR_DAMAGE`, `UNUSABLE`. |
| `asset_movement` | `id`, `entity_id`, `asset_id`, `from_site_id`, `from_space_id`, `to_site_id`, `to_space_id`, `movement_date`, `reason`, `moved_by`, `approved_by`, `status`, `created_at` | Ya | *Append-only* setelah `APPROVED`/`COMPLETED`. Mencatat mutasi antar-ruang atau antar-*site*. |
| `asset_attachment` | `id`, `entity_id`, `asset_id`, `attachment_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `attachment_type`: `PHOTO`, `PURCHASE_INVOICE`, `WARRANTY_CARD`, `MANUAL`, `DISPOSAL_DOC`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Aset (`asset.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Registrasi / Aktivasi | `ACTIVE` | `asset_tag`, `site_id`, `category_id`, dan data wajib terisi. |
| `ACTIVE` | Mulai perbaikan | `UNDER_MAINTENANCE` | Dipicu manual atau otomatis saat *work order* `maintenance` berjalan. |
| `UNDER_MAINTENANCE` | Perbaikan selesai | `ACTIVE` | Kondisi diperbarui sesuai hasil perbaikan. |
| `ACTIVE` | Tidak digunakan sementara | `IDLE` | Muncul pada laporan optimasi aset (*underutilized*). |
| `IDLE` | Digunakan kembali | `ACTIVE` | Lokasi ruang dikonfirmasi. |
| `ACTIVE` / `IDLE` | Ajukan penghapusan aset | `PENDING_DISPOSAL` | Wajib `reason` & dokumen pendukung. |
| `PENDING_DISPOSAL` | Setujui *disposal* | `DISPOSED` | Wajib *approval* (SoD); dicatat ke `audit_log`; tidak lagi masuk aset aktif *site*. |
| `ACTIVE` / `IDLE` | Dinyatakan hilang/rusak total | `LOST` / `WRITTEN_OFF` | Wajib `reason`, berita acara (RustFS), dan *approval* (SoD). |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Query dan mutasi aset wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Konsistensi Lokasi**: Jika `space_id` diisi, ruang tersebut harus berada di `site_id` (dan `floor_id`) yang sama dalam `entity_id` yang sama.
3. **Multi-Currency**:
   - `acquisition_cost_idr` dihitung otomatis dari `acquisition_cost × exchange_rate_to_idr` menggunakan `BigDecimal`.
   - Jika `currency_code = 'IDR'`, maka `exchange_rate_to_idr = 1`.
4. **Mutasi Aset**:
   - Mutasi antar-*site* wajib melalui pencatatan `asset_movement` dan *approval* (SoD).
   - Mutasi yang sudah `COMPLETED` otomatis memperbarui `site_id`, `floor_id`, dan `space_id` pada tabel `asset`.
5. **Segregation of Duties (SoD)**: Pengaju *disposal* / *write-off* / mutasi antar-*site* tidak boleh menjadi *approver* atas transaksi yang sama.
6. **Keterkaitan Penutupan Site**: Aset berstatus `ACTIVE`, `IDLE`, atau `UNDER_MAINTENANCE` menghalangi perubahan status `site` menjadi `CLOSED` (harus dimutasi atau di-*dispose* terlebih dahulu).

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau siklus status `DISPOSED` / `WRITTEN_OFF`**.
- **Aturan & Batasan**:
  - Aset berstatus `DRAFT` yang **belum pernah direferensikan** modul lain (`maintenance`, `inspection`, `insurance`, `asset_movement`) boleh di-*hard delete*.
  - Aset yang pernah `ACTIVE` atau memiliki histori transaksi **dilarang *hard delete*** (gunakan mekanisme `PENDING_DISPOSAL` → `DISPOSED`).
  - `asset_movement` yang sudah `COMPLETED` bersifat *append-only*.
- **Dampak ke Data Terkait**: Aset `DISPOSED`/`WRITTEN_OFF`/`LOST` tidak muncul di jadwal inspeksi/*maintenance* baru, namun tetap tampil di histori inspeksi, klaim asuransi, dan laporan audit.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat **garansi aset akan berakhir** (`warranty_expiry_date`, mis. H-30 sebelum habis).
  - Peringatan aset berstatus `IDLE` melebihi batas hari tertentu untuk tinjauan optimasi/relokasi.
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Pemeriksaan harian garansi aset yang akan berakhir dan pengiriman notifikasi ke `PROP_ASSET` / PIC `site`.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `asset`.
- Perubahan nilai perolehan/mata uang (`acquisition_cost`, `currency_code`, `exchange_rate_to_idr`).
- Perubahan status aset (terutama `PENDING_DISPOSAL`, `DISPOSED`, `LOST`, `WRITTEN_OFF`) beserta alasan.
- Persetujuan dan penyelesaian `asset_movement`.
- Upload atau penghapusan dokumen berita acara (`DISPOSAL_DOC`).

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update | Mutasi | Ajukan Disposal | Approve Disposal/Mutasi | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `PROP_ASSET` | Ya | Ya | Ya | Ajukan | Ya | — | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `INSURANCE` | — | Ya | — | — | — | — | Entitas & *site* ditugaskan |
| `FINANCE_AP` / `AUDITOR` / `REPORT_VIEWER` | — | Ya | — | — | — | — | Entitas ditugaskan |
| `SYS_ADMIN` | Ya | Ya | Ya | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Foto aset, faktur pembelian, kartu garansi, manual, berita acara *disposal*: `image/jpeg`, `image/png`, `image/webp`, `application/pdf` (maks. 10 MB per file).
- Disimpan di RustFS (`entities/{entityId}/assets/{assetId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Kategori Aset: `/api/asset-categories`.
  - Aset: `GET/POST /api/assets`, `GET/PUT/DELETE /api/assets/{id}`, `PATCH /api/assets/{id}/status`.
  - Mutasi: `GET/POST /api/assets/{assetId}/movements`, `PATCH /api/asset-movements/{movementId}/approve`.
  - Lampiran: `GET/POST /api/assets/{assetId}/attachments`, `DELETE /api/assets/{assetId}/attachments/{attachmentId}`.
  - View & JS modular:
    - `views/menus/assetCategories.html` + `js/menus/assetCategories.js`
    - `views/menus/assets.html` + `js/menus/assets.js`
    - `views/menus/assetMovements.html` + `js/menus/assetMovements.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Opsional: endpoint *read-only* `GET /v1/assets` untuk rekonsiliasi inventaris dengan sistem ERP/akuntansi sesuai `shared-contracts/openapi.yaml`.
