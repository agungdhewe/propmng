# Business Rules & Domain Design — Property Management (`propmng`)

Dokumen ini berisi gambaran umum sistem, tujuan bisnis, aturan bisnis inti, urutan alur kerja (*workflow*), serta daftar modul pada aplikasi **Property Management (`propmng`)**.

Detail aturan bisnis untuk masing-masing modul didefinisikan secara terpisah di `docs/modules/<nama-modul>.md`. Konteks strategis, manfaat bisnis, dan KPI keberhasilan sistem didokumentasikan di [business-brief.md](business-brief.md).

---

## 1. Gambaran Umum Sistem

**`propmng`** adalah sistem **Corporate Property & Site Management** yang berfokus untuk mengelola seluruh *site* (cabang/lokasi) yang digunakan oleh perusahaan—baik berstatus **milik sendiri** maupun **sewa**—beserta aset-aset yang berhubungan dengan *site* tersebut, termasuk kebutuhan **inspeksi** berkala.

---

## 2. Tujuan Bisnis Utama

### A. Efisiensi Biaya Operasional
- Mengurangi biaya operasional properti.
- Menghindari pembayaran denda keterlambatan.
- Mengoptimalkan biaya sewa dan *maintenance*.
- Mengurangi potensi pembayaran invoice ganda.
- Memperkuat negosiasi dengan vendor.

### B. Financial Control & Transparency
- Monitoring biaya seluruh cabang secara terpusat.
- Perbandingan *budget versus actual* secara terpusat.
- Monitoring invoice dan *payment schedule*.
- Mengetahui biaya per meter persegi (*cost per sqm*).
- Mengetahui histori kenaikan harga vendor.

### C. Risk Management & Compliance
- Mencegah izin kedaluwarsa (*expired permits*).
- Memastikan asuransi tetap aktif.
- Mengontrol masa berlaku kontrak sewa.
- Memastikan dokumen legal tersimpan dengan aman.
- Menyediakan *audit trail* untuk pemeriksaan internal maupun eksternal.

### D. Asset Optimization
- Mengetahui utilisasi ruang.
- Mengidentifikasi ruang yang tidak optimal.
- Mengoptimalkan luas sewa.
- Mendukung keputusan relokasi atau konsolidasi cabang.

### E. Management Decision Support
- Data seluruh lokasi terpusat dalam satu sistem.
- Laporan otomatis untuk manajemen.
- Analisis tren biaya.
- Identifikasi lokasi dengan pengeluaran tinggi.
- Pengambilan keputusan berdasarkan data aktual.

---

## 3. Daftar Modul

### Fase 0 — Fondasi & Master Data Inti

| No | Modul | Deskripsi Singkat | Dokumen Detail |
| :---: | :--- | :--- | :--- |
| 1 | **Entitas, RBAC & Konfigurasi** | Manajemen *multi-entity* (perusahaan), user, role & hak akses per entitas/*site*, master mata uang & kurs (IDR utama), setting pengingat per modul, notifikasi, dan *audit trail* terpusat. | `docs/modules/auth-rbac-entity.md` |
| 2 | **Site & Ruang** | Data cabang/lokasi (*site*) milik sendiri maupun sewa, hierarki lantai/ruang/area, luas (`m²`), kapasitas, status utilisasi ruang, foto & denah (RustFS). | `docs/modules/site-space.md` |
| 3 | **Vendor & Rekanan** | Master *landlord*, kontraktor *maintenance*, perusahaan asuransi, konsultan legal, histori kenaikan harga vendor, serta evaluasi kualitas & performa vendor. | `docs/modules/vendor.md` |
| 4 | **Aset Site** | Inventaris aset di *site* (AC, genset, lift, CCTV, perangkat gedung, dll.), nilai perolehan (*multi-currency*), kondisi, lokasi ruang, dan riwayat aset. | `docs/modules/asset.md` |

### Fase 1 — Komersial, Kepatuhan & Risiko

| No | Modul | Deskripsi Singkat | Dokumen Detail |
| :---: | :--- | :--- | :--- |
| 5 | **Kontrak Sewa** | Kontrak sewa properti/*site*, periode sewa, skema harga & eskalasi, deposit, jadwal tagihan, adendum/perpanjangan/terminasi, serta pengingat habis kontrak. | `docs/modules/lease-contract.md` |
| 6 | **Legal & Perizinan** | Dokumen legal (sertifikat, akta, IMB/PBG, SLF, izin operasional, dll.), penyimpanan aman di RustFS, masa berlaku & pengingat kedaluwarsa. | `docs/modules/legal-permit.md` |
| 7 | **Asuransi** | Polis asuransi *site* & aset, nilai pertanggungan & premi (*multi-currency*), masa berlaku, pencatatan klaim, serta pengingat perpanjangan polis. | `docs/modules/insurance.md` |

### Fase 2 — Operasional & Keuangan

| No | Modul | Deskripsi Singkat | Dokumen Detail |
| :---: | :--- | :--- | :--- |
| 8 | **Maintenance & Work Order** | Tiket kerusakan (*corrective*), jadwal *preventive maintenance*, *work order* ke vendor, estimasi vs realisasi biaya, dan lampiran bukti pengerjaan. | `docs/modules/maintenance.md` |
| 9 | **Inspeksi Berkala** | Template checklist inspeksi *site*/aset, jadwal inspeksi berkala, input hasil & foto lapangan, temuan & eskalasi ke *maintenance*/legal. | `docs/modules/inspection.md` |
| 10 | **Budgeting** | Rencana anggaran periodik per entitas, *site*, dan kategori biaya (sewa, *maintenance*, perizinan, asuransi, operasional) untuk perbandingan *budget vs actual*. | `docs/modules/budget.md` |
| 11 | **Invoice & Pembayaran** | Pencatatan invoice dari kontrak/*maintenance*/asuransi/izin, validasi anti-duplikasi invoice, *approval*, *payment schedule*, pembayaran *multi-currency* (asli + kurs + ekuivalen IDR), dan bukti bayar (RustFS). | `docs/modules/invoice-payment.md` |

### Fase 3 — Analitik & Integrasi Eksternal

| No | Modul | Deskripsi Singkat | Dokumen Detail |
| :---: | :--- | :--- | :--- |
| 12 | **Dashboard & Laporan Manajemen** | Monitoring biaya terpusat, *budget vs actual*, *cost per sqm*, utilisasi ruang, histori harga & performa vendor, lokasi pengeluaran tertinggi/anomali, dashboard kepatuhan/kedaluwarsa, *My Worklist* PIC, indikator kelengkapan data, serta *Employee Workload & Performance Dashboard*. | `docs/modules/reporting-analytics.md` |
| 13 | **Integrasi Eksternal (`openapi`)** | Endpoint API-to-API untuk integrasi aplikasi eksternal/ERP (autentikasi non-session, rate limit Redis, kontrak di `shared-contracts/openapi.yaml`). | `docs/modules/openapi-integration.md` |

---

## 4. Urutan Input & Alur Kerja Utama

```mermaid
flowchart TD
    M1["1. Entitas, RBAC & Konfigurasi"] --> M2["2. Site & Ruang"]
    M1 --> M3["3. Vendor & Rekanan"]
    M1 --> M10["10. Budgeting"]
    M2 --> M4["4. Aset Site"]
    M2 --> M5["5. Kontrak Sewa"]
    M3 --> M5
    M2 --> M6["6. Legal & Perizinan"]
    M2 --> M7["7. Asuransi"]
    M4 --> M7
    M2 --> M8["8. Maintenance & Work Order"]
    M3 --> M8
    M4 --> M8
    M2 --> M9["9. Inspeksi Berkala"]
    M4 --> M9
    M9 -. "temuan tindak lanjut" .-> M8
    M5 --> M11["11. Invoice & Pembayaran"]
    M6 --> M11
    M7 --> M11
    M8 --> M11
    M10 --> M12["12. Dashboard & Laporan Manajemen"]
    M11 --> M12
    M2 --> M12
    M9 --> M12
    M11 -. "sinkronisasi ERP" .-> M13["13. Integrasi OpenAPI"]
```

Urutan input dasar sistem:
1. **Fondasi**: Siapkan data entitas perusahaan, role/user, mata uang & kurs, serta konfigurasi pengingat.
2. **Master Data**: Daftarkan *site* & ruang, vendor/rekanan, dan aset yang terkait dengan *site*.
3. **Komersial & Kepatuhan**: Catat kontrak sewa (untuk *site* sewa), dokumen legal/perizinan, dan polis asuransi.
4. **Operasional & Keuangan**: Susun budget periodik, jalankan *maintenance* dan inspeksi berkala, lalu proses invoice & pembayaran terkait.
5. **Monitoring & Integrasi**: Pantau biaya, kepatuhan, dan utilisasi melalui dashboard manajemen serta sinkronkan data ke sistem eksternal via `openapi` bila diperlukan.

---

## 5. Aturan Bisnis Umum & Hak Akses

### A. Multi-Entity (Banyak Perusahaan)
- Sistem mendukung banyak entitas perusahaan (*multi-entity*) dalam satu instance.
- Setiap data operasional (*site*, aset, kontrak, perizinan, asuransi, *maintenance*, invoice, pembayaran, inspeksi) wajib terkait dengan entitas perusahaan pemiliknya.
- Pengguna hanya dapat mengakses data sesuai entitas perusahaan dan/atau *site* yang diberikan hak aksesnya.

### B. Multi-Currency & Pengukuran
- Sistem mendukung **multiple currency** dengan **IDR** sebagai mata uang utama (*base/reporting currency*).
- Transaksi lintas mata uang harus menyimpan minimal: kode mata uang transaksi (ISO 4217), nominal asli, kurs konversi (*exchange rate*), dan nominal ekuivalen dalam mata uang utama (IDR) untuk konsolidasi laporan lintas cabang/entitas.
- Aturan pembulatan dan presisi desimal mengikuti standar mata uang terkait (misal IDR tanpa desimal, mata uang asing sesuai presisi ISO 4217).
- Satuan luas standar menggunakan meter persegi (`m²` / *sqm*) sebagai dasar perhitungan metrik seperti *cost per sqm*.

### C. Anti-Duplikasi Transaksi
- Untuk mencegah pembayaran invoice ganda, setiap modul invoice/pembayaran wajib mendefinisikan kunci unik bisnis (misalnya kombinasi entitas, vendor, dan nomor invoice) serta validasi idempotensi saat proses pembayaran.

### D. Kebijakan Penghapusan Data (*Soft Delete* vs *Hard Delete*)
- Kebijakan *soft delete* atau *hard delete* (termasuk syarat, batasan status, dan efek kaskade) ditentukan secara eksplisit di masing-masing dokumen modul `docs/modules/<nama-modul>.md`.

### E. Pengingat (*Reminder*) & Kepatuhan
- Ambang batas waktu dan mekanisme pengingat (misalnya masa berlaku kontrak sewa, perizinan, asuransi, jadwal inspeksi, dan jatuh tempo invoice) **dapat dikonfigurasi sesuai kebutuhan masing-masing modul** dan dirinci di `docs/modules/<nama-modul>.md`.

### F. Hak Akses (*Role*), *Segregation of Duties* & Cakupan Data
- Sistem menerapkan *Role-Based Access Control* (RBAC) yang dipadukan dengan cakupan akses per **entitas perusahaan** dan/atau ***site***.
- Kelompok fungsi peran standar (dapat disesuaikan dengan struktur organisasi masing-masing entitas):
  - **Property & Asset**: pengelolaan *site*, ruang, utilisasi, dan inventaris aset.
  - **Lease & Legal**: pengelolaan kontrak sewa, dokumen legal, dan perizinan.
  - **Insurance & Compliance**: pengelolaan polis asuransi, klaim, dan pemantauan kepatuhan/kedaluwarsa.
  - **Vendor Management**: pengelolaan data rekanan, histori harga, dan evaluasi performa vendor.
  - **Invoice & Payment**: pencatatan invoice, penjadwalan pembayaran, dan pencatatan realisasi bayar.
  - **Reporting & Analytics**: akses dashboard manajemen, laporan biaya, *budget vs actual*, dan produktivitas.
  - **System Administrator**: pengelolaan entitas, user, role, konfigurasi pengingat, dan *audit log*.
  - **Kolaborasi Lintas Divisi** (*Finance, Procurement, Legal, Branch/Site*): akses baca/tindak lanjut terbatas sesuai kewenangan.
- **Segregation of Duties (SoD)**: Pembuat/pengaju transaksi (misal kontrak sewa, *work order*, invoice, pembayaran) **tidak boleh** bertindak sebagai *approver* atas transaksi yang sama.

### G. *Workflow Approval* Terdokumentasi
- Setiap proses persetujuan atas transaksi kritis (misal kontrak baru/adendum, *work order* di atas batas nominal tertentu, invoice, pembayaran, void/pembatalan) **wajib** melalui alur *approval* terdokumentasi di dalam sistem, bukan melalui komunikasi terpisah.
- Sistem harus menyimpan pelaku, waktu, keputusan (*approve/reject/revise*), dan catatan/alasan pada setiap langkah *approval*, serta menampilkan daftar *pending approval*.

### H. Kelengkapan Data (*Data Completeness*) & *My Worklist*
- Sistem menyediakan indikator kelengkapan data dan dokumen wajib pada *site*, kontrak, perizinan, dan asuransi (mendukung pemantauan *expiry* 100% terdaftar dan kelengkapan data properti).
- Setiap pengguna/PIC memiliki ringkasan prioritas harian (*My Worklist*) yang menampilkan:
  - Tugas/pekerjaan yang harus diselesaikan hari ini dan *outstanding task*.
  - Kontrak, izin, dan asuransi yang akan berakhir.
  - Invoice yang harus diproses dan *approval* yang masih tertunda.
  - Dokumen atau data properti yang belum lengkap.
  - Vendor yang perlu dievaluasi.
  - *Site*/cabang dengan biaya operasional tidak wajar (anomali).
