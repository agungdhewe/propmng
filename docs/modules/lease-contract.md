# Modul: Kontrak Sewa (`lease-contract`)

---

## 1. Tujuan & Ruang Lingkup
Modul ini mengelola siklus hidup **kontrak sewa properti/*site*** — mulai dari pengajuan *draft*, persetujuan (*approval*), periode aktif, jadwal pembayaran/tagihan sewa, eskalasi harga, uang jaminan (*security deposit*), adendum/perpanjangan (*renewal*), hingga terminasi/berakhirnya kontrak.

Mendukung tujuan bisnis utama: **Efisiensi Biaya Operasional** (mengoptimalkan biaya sewa & menghindari denda keterlambatan), **Financial Control** (*payment schedule* & histori biaya sewa), dan **Risk Management & Compliance** (mengontrol masa berlaku kontrak sewa & pengingat otomatis).

**In-Scope:**
- Pencatatan **Kontrak Sewa** (`lease_contract`) untuk *site* berstatus `LEASED` / `PARTIAL_LEASED`, terhubung ke `vendor` (*landlord*).
- Dukungan **multi-currency** (mata uang asli kontrak, nominal asli, kurs konversi, nominal ekuivalen IDR).
- Skema **jadwal sewa & pembayaran (`lease_schedule`)** termasuk biaya sewa, *service charge* (opsional), dan eskalasi harga per periode.
- Pencatatan **uang jaminan (*security deposit*)** dan status pengembaliannya.
- **Adendum / perpanjangan kontrak (`lease_amendment`)** yang terhubung ke kontrak induk untuk menjaga histori lengkap.
- Pengingat otomatis berakhirnya kontrak dan jadwal jatuh tempo tagihan.
- Penyimpanan dokumen kontrak bertanda tangan di RustFS.

**Out-of-Scope:**
- Pencatatan realisasi pembayaran & bukti transfer (dikelola di `invoice-payment.md`).
- Dokumen kepemilikan/sertifikat/perizinan properti (dikelola di `legal-permit.md`).

---

## 2. Entitas, Relasi & Aturan Data

| Tabel / Entitas | Field Utama | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `lease_contract` | `id`, `entity_id`, `site_id`, `vendor_id`, `contract_number`, `title`, `lease_type`, `leased_area_sqm`, `start_date`, `end_date`, `notice_period_days`, `currency_code`, `total_contract_value`, `exchange_rate_to_idr`, `total_contract_value_idr`, `payment_frequency`, `escalation_type`, `escalation_rate_pct`, `deposit_amount`, `deposit_amount_idr`, `deposit_status`, `status`, `parent_contract_id`, `pic_user_id`, `submitted_by`, `approved_by`, `approved_at`, `termination_date`, `termination_reason`, `is_deleted`, `deleted_at`, `created_at`, `updated_at` | Ya | Unik `(entity_id, contract_number)`. `end_date > start_date`. Semua nominal `NUMERIC(18,2)` (≥ 0), kurs `NUMERIC(20,6)` (> 0), luas `NUMERIC(14,2)`. `payment_frequency`: `MONTHLY`, `QUARTERLY`, `SEMI_ANNUAL`, `ANNUAL`, `LUMP_SUM`, `CUSTOM`. `deposit_status`: `NONE`, `PENDING`, `PAID`, `PARTIAL_REFUNDED`, `REFUNDED`, `FORFEITED`. |
| `lease_schedule` | `id`, `entity_id`, `contract_id`, `period_no`, `charge_type`, `period_start`, `period_end`, `due_date`, `currency_code`, `amount`, `exchange_rate_to_idr`, `amount_idr`, `invoice_id`, `status`, `notes` | Ya | Unik `(contract_id, period_no, charge_type)`. `charge_type`: `BASE_RENT`, `SERVICE_CHARGE`, `DEPOSIT`, `OTHER`. `status`: `SCHEDULED`, `INVOICED`, `PAID`, `CANCELLED`. |
| `lease_amendment` | `id`, `entity_id`, `contract_id`, `amendment_number`, `amendment_type`, `effective_date`, `description`, `new_end_date`, `new_total_value`, `new_leased_area_sqm`, `status`, `submitted_by`, `approved_by`, `approved_at`, `created_at` | Opsional | Unik `(contract_id, amendment_number)`. `amendment_type`: `EXTENSION`, `PRICE_ADJUSTMENT`, `AREA_CHANGE`, `TERM_MODIFICATION`, `OTHER`. |
| `lease_document` | `id`, `entity_id`, `contract_id`, `amendment_id`, `doc_type`, `object_key`, `original_filename`, `mime_type`, `file_size_bytes`, `uploaded_by`, `created_at` | Opsional | `doc_type`: `SIGNED_CONTRACT`, `DRAFT_CONTRACT`, `AMENDMENT`, `HANDOVER_BAST`, `DEPOSIT_RECEIPT`, `TERMINATION_LETTER`, `OTHER`. Disimpan di RustFS. |

---

## 3. Status & *State Machine*

### Status Kontrak Sewa (`lease_contract.status`)

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Ajukan persetujuan | `PENDING_APPROVAL` | Field wajib, periode, `vendor_id`, `site_id`, dan jadwal awal terisi. |
| `PENDING_APPROVAL` | Revisi / Tolak | `DRAFT` | Wajib alasan/catatan; dicatat ke `audit_log`. |
| `PENDING_APPROVAL` | Setujui (*Approve*) | `ACTIVE` | Wajib SoD (`submitted_by != approved_by`). Kontrak aktif dan pengingat dijadwalkan. |
| `ACTIVE` | Mendekati `end_date` (sesuai konfigurasi) | `EXPIRING_SOON` | Diperbarui otomatis oleh *scheduled job* (tetap aktif secara hukum). |
| `ACTIVE` / `EXPIRING_SOON` | Diperpanjang dengan kontrak baru | `RENEWED` | Terhubung ke kontrak baru via `parent_contract_id`. |
| `ACTIVE` / `EXPIRING_SOON` | Melewati `end_date` | `EXPIRED` | Diperbarui otomatis oleh *scheduled job*. |
| `ACTIVE` / `EXPIRING_SOON` | Terminasi dini | `TERMINATED` | Wajib `termination_date`, `termination_reason`, dokumen, & *approval* (SoD). Jadwal `SCHEDULED` tersisa menjadi `CANCELLED`. |
| `DRAFT` | Batal | `CANCELLED` | Wajib alasan. |

---

## 4. Aturan Bisnis & Validasi
1. **Isolasi Multi-Entity & Cakupan Site**: Seluruh operasi wajib memvalidasi `entity_id` dan hak akses `user_site_access`.
2. **Validasi Site & Vendor**: `site_id` harus milik `entity_id` yang sama dan idealnya bertipe `LEASED`/`PARTIAL_LEASED`; `vendor_id` harus berstatus `ACTIVE` (tidak `SUSPENDED`/`BLACKLISTED`) saat pengajuan kontrak baru.
3. **Presisi & Multi-Currency**:
   - Semua nominal dihitung dengan `BigDecimal` / `NUMERIC(18,2)`, kurs dengan `NUMERIC(20,6)`.
   - `total_contract_value_idr = total_contract_value × exchange_rate_to_idr`.
   - Jika `currency_code = 'IDR'`, maka `exchange_rate_to_idr = 1`.
4. **Anti-Overlap Kontrak**: Sistem memberi *warning* (atau menolak jika bukan `PARTIAL_LEASED`) apabila terdapat dua kontrak `ACTIVE` untuk `site_id` yang sama dengan periode tanggal yang tumpang tindih.
5. **Integrasi Harga Vendor**: Saat kontrak disetujui (`ACTIVE`), harga sewa per `m²`/periode direkomendasikan tercatat ke `vendor_price_history` di modul `vendor` untuk analisis kenaikan harga.
6. **Segregation of Duties (SoD)**: `submitted_by` tidak boleh sama dengan `approved_by` pada kontrak, adendum, maupun terminasi dini.
7. **Keterkaitan Invoice**: `lease_schedule` yang sudah berstatus `INVOICED` atau `PAID` tidak boleh diubah nominal/tanggal jatuh temponya tanpa mekanisme adendum/koreksi.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: ***Soft delete* (`is_deleted = true`, `deleted_at`) atau siklus status `CANCELLED`/`TERMINATED`**.
- **Aturan & Batasan**:
  - Kontrak berstatus `DRAFT` atau `CANCELLED` yang **belum pernah disetujui** dan belum memiliki referensi invoice boleh di-*hard delete*.
  - Kontrak yang pernah `ACTIVE`, `EXPIRING_SOON`, `RENEWED`, `EXPIRED`, atau `TERMINATED` **dilarang *hard delete*** demi kebutuhan audit dan histori biaya.
  - `lease_amendment` yang sudah `APPROVED` tidak boleh dihapus.
- **Dampak ke Data Terkait**: Terminasi kontrak membatalkan `lease_schedule` yang masih `SCHEDULED`, namun tidak mengubah jadwal yang sudah `INVOICED`/`PAID`.

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat** *(mengacu `reminder_setting`)*:
  - Pengingat **berakhirnya kontrak sewa** (default awal: `days_before = [60, 30]`, dapat dikonfigurasi per entitas/modul termasuk memperhitungkan `notice_period_days`).
  - Pengingat **jadwal jatuh tempo tagihan sewa** (`lease_schedule.due_date`) sebelum jatuh tempo agar tidak terkena denda keterlambatan.
- **Penerima Notifikasi**: `LEASE_LEGAL`, `pic_user_id`, dan `FINANCE_AP` (khusus jatuh tempo tagihan).
- **Job Terjadwal** *(wajib distributed lock Redis/ShedLock)*:
  - Job harian memperbarui status `ACTIVE` → `EXPIRING_SOON` → `EXPIRED` dan mengirim notifikasi pengingat.

---

## 7. Audit Trail
Operasi berikut **wajib** mencatat `audit_log`:
- Create, update, *soft delete*, dan *hard delete* kontrak sewa.
- Perubahan harga sewa, `leased_area_sqm`, `end_date`, mata uang/kurs, atau nilai deposit (**operasi sensitif**).
- Pengajuan, *approval*, penolakan, perpanjangan, dan **terminasi dini** kontrak beserta alasan.
- Persetujuan `lease_amendment`.
- Upload atau penghapusan `SIGNED_CONTRACT` / `TERMINATION_LETTER`.

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update (Draft) | Ajukan | Approve / Terminate | Kelola Dokumen | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `LEASE_LEGAL` | Ya | Ya | Ya | Ya | — | Ya | Entitas & *site* ditugaskan |
| `PROP_MANAGER` / Approver | Ya | Ya | Ya | Ya | Ya (SoD) | Ya | Entitas ditugaskan |
| `FINANCE_AP` | — | Ya | — | — | — | Read | Entitas & *site* ditugaskan |
| `PROP_ASSET` / `VENDOR_MGR` | — | Ya | — | — | — | Read | Entitas & *site* ditugaskan |
| `REPORT_VIEWER` / `AUDITOR` | — | Ya | — | — | — | Read | Entitas ditugaskan |
| `SYS_ADMIN` | — | Ya | — | — | — | — | Semua / sesuai assignment |

---

## 9. Lampiran / Dokumen (RustFS)
- Kontrak bertanda tangan, adendum, BAST, bukti deposit, surat terminasi: `application/pdf`, `image/jpeg`, `image/png` (maks. 25 MB per file).
- Disimpan di RustFS (`entities/{entityId}/leases/{contractId}/{uuid}.{ext}`) dengan validasi tipe MIME dan ukuran di backend.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`** (`propmng.frontend`):
  - Kontrak: `GET/POST /api/lease-contracts`, `GET/PUT/DELETE /api/lease-contracts/{id}`, `POST /api/lease-contracts/{id}/submit`, `POST /api/lease-contracts/{id}/approve`, `POST /api/lease-contracts/{id}/reject`, `POST /api/lease-contracts/{id}/terminate`, `POST /api/lease-contracts/{id}/renew`.
  - Jadwal & Adendum: `/api/lease-contracts/{contractId}/schedules`, `/api/lease-contracts/{contractId}/amendments`.
  - Dokumen: `/api/lease-contracts/{contractId}/documents`.
  - View & JS modular:
    - `views/menus/leaseContracts.html` + `js/menus/leaseContracts.js`
    - `views/menus/leaseSchedules.html` + `js/menus/leaseSchedules.js`
- **Backend `openapi`** (`propmng.openapi`):
  - Opsional: endpoint *read-only* `GET /v1/lease-contracts` untuk sinkronisasi komitmen sewa ke ERP sesuai `shared-contracts/openapi.yaml`.
