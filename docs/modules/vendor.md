# Modul: Vendor & Rekanan (`vendor`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola seluruh data **vendor/rekanan** yang bekerja sama dengan perusahaan (*multi-entity*) — termasuk *landlord*/pemilik properti sewa, kontraktor *maintenance*, perusahaan/broker asuransi, konsultan legal, dan supplier terkait properti — beserta **histori kenaikan harga** dan **evaluasi kualitas & performa vendor**.

Mendukung tujuan bisnis utama: **Efisiensi Biaya Operasional** (memperkuat negosiasi dengan vendor), **Financial Control** (mengetahui histori kenaikan harga vendor), dan **Governance** (evaluasi vendor objektif).

**In-Scope:**
- Master **Vendor / Rekanan** per entitas perusahaan (termasuk informasi pajak, rekening bank, kategori layanan, dan kontak PIC).
- Histori **perubahan/kenaikan harga** layanan atau item vendor (*multi-currency*).
- **Evaluasi performa & kualitas vendor** secara periodik (skor, catatan, rekomendasi lanjut/evaluasi/blacklist).
- Siklus hidup vendor (`DRAFT`, `ACTIVE`, `SUSPENDED`, `BLACKLISTED`, `INACTIVE`).
- Dokumen legalitas vendor (NPWP, akta, NIB, SLA, dll.) di RustFS.

**Out-of-Scope:**
- Proses *e-procurement* / tender lengkap (PR/RFQ/bidding).
- Pembuatan kontrak sewa (diatur di `lease-contract.md`) dan *work order* (diatur di `maintenance.md`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `vendor` | `id`, `entity_id`, `code`, `name`, `vendor_type`, `tax_id`, `is_pkp`, `address`, `city`, `country_code`, `email`, `phone`, `default_currency_code`, `payment_term_days`, `status`, `avg_rating_score`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, code)`. `vendor_type`: `LANDLORD`, `MAINTENANCE`, `INSURANCE`, `LEGAL`, `SUPPLIER`, `OTHER` (atau relasi multi-kategori). `avg_rating_score` `NUMERIC(3,2)` (0–5). |
| `vendor_category_map` | `vendor_id`, `category_code` | Ya | PK komposit `(vendor_id, category_code)` bila satu vendor melayani beberapa kategori. |
| `vendor_contact` | `id`, `entity_id`, `vendor_id`, `full_name`, `position`, `email`, `phone`, `is_primary`, `is_active` | Ya | Minimal satu kontak `is_primary = true` untuk vendor `ACTIVE`. |
| `vendor_bank_account` | `id`, `entity_id`, `vendor_id`, `bank_name`, `account_number`, `account_holder_name`, `currency_code`, `is_primary`, `is_active` | Opsional | Perubahan rekening bank termasuk operasi sensitif (**wajib audit trail & verifikasi/approval**). |
| `vendor_price_history` | `id`, `entity_id`, `vendor_id`, `service_category`, `item_name`, `unit_label`, `currency_code`, `unit_price`, `exchange_rate_to_idr`, `unit_price_idr`, `previous_price`, `price_change_pct`, `effective_date`, `ref_module`, `ref_id`, `notes`, `recorded_by`, `created_at` | Ya | *Append-only*. Semua nominal `NUMERIC(18,2)`, kurs `NUMERIC(20,6)`, persentase `NUMERIC(8,2)`. |
| `vendor_evaluation` | `id`, `entity_id`, `vendor_id`, `period_start`, `period_end`, `quality_score`, `timeliness_score`, `cost_score`, `compliance_score`, `overall_score`, `recommendation`, `strengths`, `weaknesses`, `evaluator_user_id`, `evaluated_at`, `status` | Ya | Skor 1.00–5.00 (`NUMERIC(3,2)`). `recommendation`: `RETAIN`, `RETAIN_WITH_NOTES`, `RE_EVALUATE`, `BLACKLIST`. |
| `vendor_document` | `id`, `entity_id`, `vendor_id`, `doc_type`, `doc_number`, `issue_date`, `expiry_date`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `doc_type`: `NPWP`, `NIB`, `AKTA`, `SLA`, `CONTRACT_SAMPLE`, `BANK_LETTER`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Vendor (`vendor.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Aktivasi | `ACTIVE` | Data wajib, kategori, dan kontak utama terisi. |
| `ACTIVE` | Pembekuan sementara | `SUSPENDED` | Memerlukan `reason`; tidak dapat dipilih pada transaksi baru (*work order*/kontrak baru). |
| `SUSPENDED` | Aktifkan kembali | `ACTIVE` | Memerlukan `reason` & persetujuan (*approval*). |
| `ACTIVE` / `SUSPENDED` | Masukkan daftar hitam | `BLACKLISTED` | Wajib `reason` & *approval* (SoD); muncul peringatan keras di histori vendor. |
| `ACTIVE` / `SUSPENDED` | Nonaktifkan | `INACTIVE` | Tidak muncul di dropdown transaksi baru; riwayat lama tetap utuh. |
| `INACTIVE` | Aktifkan kembali | `ACTIVE` | Dicatat ke `audit_log`. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity**: Vendor terikat ke `entity_id`. Seluruh operasi hanya dapat mengakses vendor pada entitas yang diizinkan untuk pengguna tersebut.
2. **Pencegahan Duplikasi**: `code` unik per `entity_id`. Sistem menampilkan peringatan (*warning*) bila `tax_id` (NPWP) yang sama sudah terdaftar aktif di `entity_id` yang sama.
3. **Multi-Currency & Histori Kenaikan Harga**:
   - Setiap entri `vendor_price_history` menyimpan `currency_code`, `unit_price`, `exchange_rate_to_idr`, dan `unit_price_idr` (`unit_price × exchange_rate_to_idr`).
   - `price_change_pct` dihitung otomatis terhadap harga efektif sebelumnya untuk kombinasi `(vendor_id, item_name, unit_label, currency_code)`.
   - Jika kenaikan harga melebihi ambang batas tertentu (mis. > 10% YoY), ditandai sebagai peringatan negosiasi.
4. **Evaluasi Performa Vendor**:
   - `overall_score` dihitung rata-rata berbobot dari `quality_score`, `timeliness_score`, `cost_score`, dan `compliance_score`.
   - `vendor.avg_rating_score` diperbarui otomatis dari rata-rata evaluasi berstatus final (`SUBMITTED`/`APPROVED`).
5. **Proteksi Rekening Bank**: Penambahan atau perubahan `vendor_bank_account` wajib dicatat di `audit_log` dan dianjurkan melalui verifikasi/*approval* (mencegah *payment fraud*).
6. **Segregation of Duties (SoD)**: Pengubah data vendor / pengaju *blacklist* tidak boleh menjadi *approver* atas perubahan yang sama.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau ubah status ke `INACTIVE`**.
- **Aturan & Batasan**:
  - `vendor` berstatus `DRAFT` yang **belum pernah direferensikan** kontrak/*work order*/invoice/asuransi boleh di-*hard delete*.
  - `vendor` yang pernah `ACTIVE` atau memiliki referensi transaksi **dilarang *hard delete***.
  - `vendor_price_history` bersifat *append-only* (dilarang hapus/ubah nilai historis).
  - `vendor_evaluation` yang sudah final tidak boleh dihapus; revisi dibuat sebagai evaluasi baru atau catatan tambahan.
- **Dampak ke Data Terkait**: Vendor `SUSPENDED`/`BLACKLISTED`/`INACTIVE` tidak muncul pada pilihan transaksi baru, tetapi tetap tampil pada histori kontrak, *work order*, invoice, dan laporan analisis.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Jadwal **evaluasi vendor berkala** (mis. tahunan/semesteran) untuk vendor `ACTIVE` yang belum dievaluasi dalam periode terakhir — masuk ke *My Worklist* `VENDOR_MGR`.
  - Pengingat **dokumen legalitas vendor kedaluwarsa** (`vendor_document.expiry_date`, jika diisi).
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Pemeriksaan harian dokumen vendor akan kedaluwarsa dan vendor yang jatuh jadwal evaluasi.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* `vendor`.
- Perubahan status vendor (`SUSPENDED`, `BLACKLISTED`, `INACTIVE`, re-aktivasi) beserta `reason`.
- Penambahan, perubahan, atau penonaktifan `vendor_bank_account` (nilai sebelum & sesudah).
- Pencatatan `vendor_price_history` dan finalisasi `vendor_evaluation`.
- Upload atau penghapusan `vendor_document`.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update | Suspend / Blacklist | Approve | Evaluasi | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `VENDOR_MGR` | Ya | Ya | Ya | Ajukan | — | Ya | Entitas ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya | Ya | Entitas ditugaskan |
| `PROP_ASSET` / `LEASE_LEGAL` / `INSURANCE` | — | Ya | — | — | — | Input/Ajukan | Entitas ditugaskan |
| `FINANCE_AP` | — | Ya | Verifikasi Bank | — | Verifikasi Bank | — | Entitas ditugaskan |
| `REPORT_VIEWER` / `AUDITOR` | — | Ya | — | — | — | Read | Entitas ditugaskan |
| `SYS_ADMIN` | Ya | Ya | Ya | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Dokumen legalitas & kontrak sampel: `application/pdf`, `image/jpeg`, `image/png` (maks. 10 MB per file).
- Disimpan di RustFS (`entities/{entityId}/vendors/{vendorId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Vendor: `GET/POST /api/vendors`, `GET/PUT/DELETE /api/vendors/{id}`, `PATCH /api/vendors/{id}/status`.
  - Kontak & Rekening: `/api/vendors/{vendorId}/contacts`, `/api/vendors/{vendorId}/bank-accounts`.
  - Harga & Evaluasi: `/api/vendors/{vendorId}/price-history`, `/api/vendors/{vendorId}/evaluations`.
  - Dokumen: `/api/vendors/{vendorId}/documents`.
  - View & JS modular:
    - `views/menus/vendors.html` + `js/menus/vendors.js`
    - `views/menus/vendorEvaluations.html` + `js/menus/vendorEvaluations.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Opsional: endpoint *read-only* / sinkronisasi master vendor ke ERP sesuai `shared-contracts/openapi.yaml`.
