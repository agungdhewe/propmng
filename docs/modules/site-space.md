# Modul: Site & Ruang (`site-space`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola seluruh data lokasi/cabang (*site*) yang digunakan oleh masing-masing perusahaan (*multi-entity*) — baik berstatus **milik sendiri (`OWNED`)** maupun **sewa (`LEASED`)** — beserta struktur hierarki area/lantai/ruang, luas (`m²`), kapasitas, status utilisasi ruang, serta dokumen/foto *site*.

Mendukung tujuan bisnis utama: **Asset Optimization** (utilisasi ruang, identifikasi ruang tidak optimal, keputusan relokasi/konsolidasi) dan **Financial Control** (dasar perhitungan *cost per sqm*).

**In-Scope:**
- Master **Site / Cabang / Lokasi** per entitas perusahaan.
- Struktur hierarki **Gedung/Lantai (`site_floor`)** dan **Ruang/Area (`site_space`)**.
- Pengelolaan luas (`m²`), kapasitas penghuni/unit, dan **status utilisasi ruang** beserta pencatatan histori perubahan luas/utilisasi.
- Indikator **kelengkapan data properti (*data completeness*)** untuk mendukung KPI kelengkapan data.
- Lampiran foto *site*, denah/layout lantai, dan dokumen dasar (RustFS).

**Out-of-Scope:**
- Detail nilai kontrak sewa, eskalasi, dan terminasi (diatur di `lease-contract.md`).
- Sertifikat, PBG/IMB, SLF, dan izin operasional (diatur di `legal-permit.md`).
- Inventaris aset fisik di dalam ruang (diatur di `asset.md`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `site` | `id`, `entity_id`, `code`, `name`, `site_type`, `ownership_type`, `status`, `address`, `city`, `province`, `postal_code`, `country_code`, `latitude`, `longitude`, `land_area_sqm`, `building_area_sqm`, `usable_area_sqm`, `pic_user_id`, `opened_date`, `closed_date`, `completeness_score`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, code)`. `ownership_type`: `OWNED`, `LEASED`, `PARTIAL_LEASED`. Semua luas `NUMERIC(14,2)` (≥ 0). `completeness_score` `NUMERIC(5,2)` (0–100). |
| `site_floor` | `id`, `entity_id`, `site_id`, `code`, `name`, `floor_number`, `gross_area_sqm`, `usable_area_sqm`, `sort_order`, `is_active` | Ya | Unik `(site_id, code)`. `gross_area_sqm` & `usable_area_sqm` `NUMERIC(14,2)` (≥ 0). |
| `site_space` | `id`, `entity_id`, `site_id`, `floor_id`, `code`, `name`, `space_category`, `area_sqm`, `capacity_person`, `occupied_person`, `utilization_status`, `is_active`, `notes` | Ya | Unik `(site_id, code)`. `space_category`: `OFFICE`, `BANKING_HALL`, `STORAGE`, `SERVER_ROOM`, `PARKING`, `MEETING_ROOM`, `COMMON_AREA`, `OTHER`. `utilization_status`: `OPTIMAL`, `UNDERUTILIZED`, `VACANT`, `OVERCROWDED`, `UNDER_RENOVATION`. |
| `site_area_history` | `id`, `entity_id`, `site_id`, `space_id`, `effective_date`, `land_area_sqm`, `building_area_sqm`, `usable_area_sqm`, `occupied_person`, `utilization_status`, `change_reason`, `recorded_by`, `created_at` | Ya | *Append-only*. Menyimpan riwayat perubahan luas & utilisasi untuk akurasi analisis *cost per sqm* historis. |
| `site_attachment` | `id`, `entity_id`, `site_id`, `floor_id`, `attachment_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `attachment_type`: `EXTERIOR_PHOTO`, `INTERIOR_PHOTO`, `FLOOR_PLAN`, `SITE_MAP`, `OTHER`. File disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Site (`site.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `PLANNED` | Mulai persiapan/renovasi | `UNDER_SETUP` | Lokasi dan `entity_id` sudah valid. |
| `PLANNED` / `UNDER_SETUP` | Operasionalisasi / Aktivasi | `ACTIVE` | Field wajib terisi; `opened_date` tercatat; masuk perhitungan *cost per sqm* & *data completeness*. |
| `ACTIVE` | Renovasi sementara | `UNDER_RENOVATION` | Tetap muncul di monitoring biaya; ditandai di dashboard utilisasi. |
| `UNDER_RENOVATION` | Selesai renovasi | `ACTIVE` | Luas/ruang dapat diperbarui (dicatat di `site_area_history`). |
| `ACTIVE` / `UNDER_RENOVATION` | Proses relokasi/penutupan | `CLOSING` | Memerlukan `reason` & persetujuan (*approval* bila dikonfigurasi). |
| `CLOSING` | Resmi ditutup | `CLOSED` | `closed_date` wajib diisi; wajib tidak ada kontrak sewa `ACTIVE` atau aset `ACTIVE` yang belum dipindahkan/ditutup. |
| `PLANNED` | Batal buka | `CANCELLED` | `reason` wajib diisi. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query `site`, `site_floor`, `site_space` wajib memvalidasi `entity_id` dan hak akses `user_site_access` bila user menggunakan `SELECTED_SITES`.
2. **Konsistensi Luas (`m²`)**:
   - Semua field luas menggunakan `BigDecimal` / `NUMERIC(14,2)` dan tidak boleh negatif.
   - `usable_area_sqm` pada `site_floor` tidak boleh melebihi `gross_area_sqm` (kecuali diberi override/catatan pada kondisi khusus).
   - Total `area_sqm` ruang aktif pada suatu lantai diperingatkan (*warning*) bila melebihi `usable_area_sqm` lantai.
3. **Klasifikasi Kepemilikan**: `site` dengan `ownership_type = LEASED` atau `PARTIAL_LEASED` tanpa kontrak sewa aktif akan ditandai pada indikator *data completeness* (dan muncul di *My Worklist* PIC).
4. **Perhitungan Utilisasi & *Data Completeness***:
   - `occupancy_ratio = occupied_person / capacity_person × 100%` (jika `capacity_person > 0`).
   - `completeness_score` dihitung dari keterisian atribut wajib, foto utama, koordinat/alamat, PIC, luas terverifikasi, serta kelengkapan dokumen terkait (*site*, kontrak jika sewa, izin, asuransi).
5. **Histori Luas**: Setiap perubahan `land_area_sqm`, `building_area_sqm`, atau `usable_area_sqm` pada `site` yang berstatus `ACTIVE` otomatis menambah baris ke `site_area_history`.
6. **Penutupan Site**: Tidak dapat mengubah status menjadi `CLOSED` jika masih terdapat aset aktif, tiket *maintenance* terbuka, atau kontrak sewa aktif yang belum diselesaikan/direlokasi.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) untuk `site`, dan nonaktifkan (`is_active = false`) untuk `site_floor`/`site_space`**.
- **Aturan & Batasan**:
  - `site` berstatus `PLANNED` atau `CANCELLED` yang **belum pernah direferensikan** modul lain boleh di-*hard delete* oleh admin berwenang.
  - `site` yang pernah berstatus `ACTIVE`, `UNDER_RENOVATION`, `CLOSING`, `CLOSED`, atau sudah direferensikan modul lain (`asset`, `lease-contract`, `legal-permit`, `insurance`, `maintenance`, `inspection`, `budget`, `invoice-payment`) **dilarang *hard delete***.
  - `site_area_history` bersifat *append-only* dan tidak boleh dihapus.
  - `site_attachment` yang dihapus dari UI menghapus objek di RustFS (atau menandai *deleted* sesuai retensi audit).
- **Dampak ke Data Terkait**: *Soft delete* pada `site` otomatis menonaktifkan visibilitas lantai/ruang di dropdown transaksi baru namun tetap menjaga integritas laporan historis.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Evaluasi berkala **data properti belum lengkap** (`completeness_score` di bawah ambang batas, mis. < 98%) untuk dikirim ke *My Worklist* / notifikasi PIC `site`.
  - Peringatan `site` berstatus `LEASED` tanpa kontrak aktif atau `ACTIVE` tanpa `pic_user_id`.
- **Job Terjadwal** *(wajib menggunakan distributed lock Redis/ShedLock)*:
  - Rekalkulasi periodik (mis. harian) `completeness_score` per `site` dan pemicu notifikasi ketidaklengkapan data.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `site`.
- Perubahan status `site` (terutama `CLOSING`, `CLOSED`, `CANCELLED` beserta alasan).
- Perubahan luas (`land_area_sqm`, `building_area_sqm`, `usable_area_sqm`) dan `ownership_type`.
- Perubahan `pic_user_id`.
- Upload atau penghapusan `site_attachment` (denah/dokumen utama).

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update | Delete / Close | Approve Penutupan | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `PROP_ASSET` | Ya | Ya | Ya | Ajukan | — | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `LEASE_LEGAL` | — | Ya | — | — | — | Entitas & *site* ditugaskan |
| `INSURANCE` / `FINANCE_AP` / `VENDOR_MGR` | — | Ya | — | — | — | Entitas & *site* ditugaskan |
| `REPORT_VIEWER` / `AUDITOR` | — | Ya | — | — | — | Entitas ditugaskan |
| `SYS_ADMIN` | Ya | Ya | Ya | Ya (*soft*) | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- **Foto & Denah**: `image/jpeg`, `image/png`, `image/webp`, `application/pdf` (maks. 10 MB per file).
- Disimpan di RustFS menggunakan nama objek acak/UUID (`entities/{entityId}/sites/{siteId}/{uuid}.{ext}`), divalidasi tipe MIME dan ukurannya di backend untuk mencegah *path traversal*.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Site: `GET/POST /api/sites`, `GET/PUT/DELETE /api/sites/{id}`, `PATCH /api/sites/{id}/status`, `GET /api/sites/{id}/area-history`, `GET /api/sites/{id}/completeness`.
  - Lantai & Ruang: `/api/sites/{siteId}/floors`, `/api/sites/{siteId}/spaces`.
  - Lampiran: `GET/POST /api/sites/{siteId}/attachments`, `DELETE /api/sites/{siteId}/attachments/{attachmentId}`.
  - View & JS modular:
    - `views/menus/sites.html` + `js/menus/sites.js`
    - `views/menus/siteSpaces.html` + `js/menus/siteSpaces.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Opsional: endpoint *read-only* `GET /v1/sites` untuk sinkronisasi master lokasi ke ERP/sistem eksternal sesuai `shared-contracts/openapi.yaml`.
