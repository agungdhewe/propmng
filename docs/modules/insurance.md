# Modul: Asuransi (`insurance`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola **polis asuransi properti/*site* dan aset** (kebakaran, gempa bumi, *all risk*, banjir, *public liability*, asuransi mesin/peralatan, dll.) — termasuk nilai pertanggungan, premi (*multi-currency*), masa berlaku polis, perpanjangan, **klaim asuransi**, dan pengingat otomatis agar perlindungan asuransi selalu aktif.

Mendukung tujuan bisnis utama: **Risk Management & Compliance** (memastikan asuransi tetap aktif dan mencegah *coverage gap*), **Financial Control** (monitoring premi & klaim), dan **Audit Trail**.

**In-Scope:**
- Pencatatan **Polis Asuransi (`insurance_policy`)** yang terhubung ke `entity_id` dan `vendor_id` (perusahaan/broker asuransi).
- Cakupan objek tertanggung (**`insurance_coverage_item`**): satu polis dapat melindungi satu atau banyak *site* maupun aset spesifik (*blanket/all-sites* atau per-item).
- Dukungan **multi-currency** untuk nilai pertanggungan (*sum insured*), premi, *deductible*, dan nominal klaim.
- **Klaim Asuransi (`insurance_claim`)** dari pelaporan insiden, pengajuan, verifikasi, hingga pencairan/*settlement*.
- Pengingat otomatis masa berakhirnya polis dan evaluasi *site*/aset yang belum diasuransikan.
- Penyimpanan dokumen polis, sertifikat asuransi, endorsement, dan berkas klaim di RustFS.

**Out-of-Scope:**
- Pembayaran premi asuransi dan penerimaan pencairan klaim secara akuntansi (dicatat/terintegrasi melalui `invoice-payment.md` / ERP).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `insurance_policy` | `id`, `entity_id`, `vendor_id`, `broker_vendor_id`, `policy_number`, `policy_type`, `title`, `start_date`, `end_date`, `currency_code`, `sum_insured`, `premium_amount`, `deductible_amount`, `exchange_rate_to_idr`, `sum_insured_idr`, `premium_amount_idr`, `status`, `previous_policy_id`, `pic_user_id`, `submitted_by`, `approved_by`, `approved_at`, `notes`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, vendor_id, policy_number)`. `end_date > start_date`. `policy_type`: `PROPERTY_ALL_RISK`, `FIRE`, `EARTHQUAKE`, `FLOOD`, `PUBLIC_LIABILITY`, `MACHINERY_BREAKDOWN`, `OTHER`. Nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)`. |
| `insurance_coverage_item` | `id`, `entity_id`, `policy_id`, `site_id`, `asset_id`, `coverage_description`, `sum_insured_allocated`, `sum_insured_allocated_idr` | Ya | Setiap polis `ACTIVE` wajib memiliki minimal 1 item cakupan. Unik `(policy_id, site_id, COALESCE(asset_id, nil))`. |
| `insurance_claim` | `id`, `entity_id`, `policy_id`, `site_id`, `asset_id`, `claim_number`, `incident_date`, `reported_date`, `incident_description`, `currency_code`, `claimed_amount`, `approved_amount`, `settled_amount`, `exchange_rate_to_idr`, `settled_amount_idr`, `settled_date`, `status`, `rejection_reason`, `pic_user_id`, `created_at`, `updated_at` | Opsional | Unik `(entity_id, claim_number)`. `incident_date` wajib berada di antara `policy.start_date` dan `policy.end_date`. |
| `insurance_document` | `id`, `entity_id`, `policy_id`, `claim_id`, `doc_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `doc_type`: `POLICY_DOC`, `ENDORSEMENT`, `COVER_NOTE`, `INVOICE_PREMI`, `CLAIM_FORM`, `INCIDENT_EVIDENCE`, `SETTLEMENT_LETTER`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Polis Asuransi (`insurance_policy.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan / Aktivasi | `PENDING_APPROVAL` | Data wajib, `vendor_id`, periode, nilai premi, & minimal 1 `insurance_coverage_item` terisi. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `ACTIVE` | Wajib SoD (`submitted_by != approved_by`); pengingat dijadwalkan. |
| `PENDING_APPROVAL` | Tolak / Revisi | `DRAFT` | Wajib alasan. |
| `ACTIVE` | Mendekati `end_date` (sesuai `reminder_setting`) | `EXPIRING_SOON` | Diperbarui otomatis oleh *scheduled job*; masuk *My Worklist*. |
| `ACTIVE` / `EXPIRING_SOON` | Diperpanjang polis baru | `RENEWED` | Terhubung ke polis baru via `previous_policy_id`. |
| `ACTIVE` / `EXPIRING_SOON` | Melewati `end_date` | `EXPIRED` | Diperbarui otomatis oleh *scheduled job*; memicu peringatan *coverage gap*. |
| `ACTIVE` / `EXPIRING_SOON` | Dibatalkan sebelum berakhir | `CANCELLED` | Wajib alasan & *approval* (SoD). |

### Status Klaim Asuransi (`insurance_claim.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan ke asuransi | `SUBMITTED` | Kronologi & `claimed_amount` terisi; bukti kejadian disarankan terunggah. |
| `SUBMITTED` | Verifikasi / survei | `UNDER_REVIEW` | — |
| `UNDER_REVIEW` | Disetujui asuransi | `APPROVED` | `approved_amount` diisi (≤ `claimed_amount`). |
| `UNDER_REVIEW` | Ditolak asuransi | `REJECTED` | Wajib `rejection_reason`. |
| `APPROVED` | Dana cair / selesai | `SETTLED` | `settled_amount` & `settled_date` diisi; dicatat ke `audit_log`. |
| `DRAFT` / `SUBMITTED` | Batal klaim | `CANCELLED` | Wajib alasan. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh query dan mutasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Validasi Periode Klaim**: Klaim hanya dapat diajukan bila `incident_date` jatuh dalam masa berlaku polis (`start_date ≤ incident_date ≤ end_date`) dan polis tidak berstatus `DRAFT`/`CANCELLED`.
3. **Deteksi *Coverage Gap***: Sistem menandai *site* berstatus `ACTIVE` (terutama `OWNED` atau yang mewajibkan asuransi pada kontrak sewa) yang **tidak memiliki polis `ACTIVE`/`EXPIRING_SOON`** pada dashboard kepatuhan & *data completeness*.
4. **Multi-Currency**: `sum_insured_idr`, `premium_amount_idr`, dan `settled_amount_idr` dihitung otomatis menggunakan `BigDecimal` (`NUMERIC(18,2)`) dan kurs `NUMERIC(20,6)`.
5. **Segregation of Duties (SoD)**: `submitted_by` tidak boleh sama dengan `approved_by` pada aktivasi atau pembatalan polis.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau status `CANCELLED`/`EXPIRED`**.
- **Aturan & Batasan**:
  - Polis berstatus `DRAFT` tanpa klaim dan tanpa referensi invoice boleh di-*hard delete*.
  - Polis yang pernah `ACTIVE`, `EXPIRING_SOON`, `RENEWED`, `EXPIRED`, `CANCELLED`, atau memiliki klaim **dilarang *hard delete***.
  - Klaim berstatus `SUBMITTED` ke atas dilarang *hard delete*.
- **Dampak ke Data Terkait**: Polis `EXPIRED`/`CANCELLED` tetap tersimpan untuk histori klaim, audit, dan analisis tren biaya premi.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat **berakhirnya polis asuransi** (default mis. `days_before = [60, 30, 14]`, dapat dikonfigurasi per entitas/modul).
  - Pengingat klaim yang tertahan di `SUBMITTED`/`UNDER_REVIEW` melebihi ambang hari tertentu.
- **Penerima Notifikasi**: `INSURANCE`, `pic_user_id`, dan manajemen untuk status `EXPIRED` (*coverage gap*).
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian memperbarui status `ACTIVE` → `EXPIRING_SOON` → `EXPIRED`, mendeteksi *coverage gap*, dan mengirim notifikasi.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* polis asuransi.
- Perubahan `sum_insured`, `premium_amount`, `end_date`, mata uang/kurs, atau cakupan `insurance_coverage_item`.
- *Approval*, penolakan, perpanjangan, dan pembatalan polis.
- Perubahan status klaim (`SUBMITTED`, `APPROVED`, `REJECTED`, `SETTLED`) dan nominal pencairan.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update (Draft) | Ajukan | Approve / Cancel | Kelola Klaim | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `INSURANCE` | Ya | Ya | Ya | Ya | — | Ya | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya (SoD) | Approve | Entitas ditugaskan |
| `PROP_ASSET` / `LEASE_LEGAL` | — | Ya | — | — | — | Lapor Insiden | Entitas & *site* ditugaskan |
| `FINANCE_AP` | — | Ya | — | — | — | Read (Settlement) | Entitas & *site* ditugaskan |
| `AUDITOR` / `REPORT_VIEWER` | — | Ya | — | — | — | Read | Entitas ditugaskan |
| `SYS_ADMIN` | — | Ya | — | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Polis, *endorsement*, bukti insiden, dan surat *settlement*: `application/pdf`, `image/jpeg`, `image/png`, `image/webp` (maks. 20 MB per file).
- Disimpan di RustFS (`entities/{entityId}/insurance/{policyId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Polis: `GET/POST /api/insurance-policies`, `GET/PUT/DELETE /api/insurance-policies/{id}`, `POST /api/insurance-policies/{id}/submit`, `POST /api/insurance-policies/{id}/approve`, `POST /api/insurance-policies/{id}/cancel`, `POST /api/insurance-policies/{id}/renew`.
  - Cakupan: `/api/insurance-policies/{policyId}/coverages`.
  - Klaim: `GET/POST /api/insurance-claims`, `GET/PUT /api/insurance-claims/{id}`, `PATCH /api/insurance-claims/{id}/status`.
  - Dokumen: `/api/insurance-policies/{policyId}/documents`.
  - View & JS modular:
    - `views/menus/insurancePolicies.html` + `js/menus/insurancePolicies.js`
    - `views/menus/insuranceClaims.html` + `js/menus/insuranceClaims.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Tidak diekspos secara default (opsional: ringkasan polis/premi *read-only* di `shared-contracts/openapi.yaml` bila dibutuhkan ERP).
