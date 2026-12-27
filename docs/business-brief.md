# Business Brief — Property Management (`propmng`)

Dokumen ini merangkum **konteks strategis, nilai bisnis, manfaat bagi perusahaan maupun karyawan, serta KPI keberhasilan** sistem **`propmng`**.

Untuk aturan teknis operasional, daftar modul, urutan alur kerja, dan hak akses sistem, lihat [business-rules.md](business-rules.md).

---

## 1. Pernyataan Nilai Strategis

> **`propmng` bukan sekadar sistem pencatatan properti, melainkan platform strategis untuk mengoptimalkan biaya properti, memperkuat tata kelola (*corporate governance*), dan meningkatkan produktivitas karyawan.**

Tiga hasil strategis utama:
1. **Cost Optimization** — Mengendalikan dan mengoptimalkan biaya sewa, *maintenance*, dan operasional lintas cabang.
2. **Governance & Risk Control** — Meningkatkan transparansi, kepatuhan dokumen/izin/asuransi, dan kesiapan *audit trail*.
3. **People Productivity** — Mengurangi pekerjaan administratif manual agar tim dapat fokus pada analisis dan pengambilan keputusan.

---

## 2. Transformasi Cara Kerja

| Sebelum `propmng` | Setelah `propmng` |
| :--- | :--- |
| Mencari dokumen satu per satu | Dokumen tersimpan terpusat dan aman |
| Monitoring manual lewat spreadsheet | Monitoring otomatis lintas entitas/*site* |
| Mengingat tanggal kontrak/izin secara manual | Pengingat (*reminder*) otomatis sesuai konfigurasi modul |
| Menghubungi vendor berulang kali tanpa histori | Histori harga, kontrak, dan evaluasi vendor tersedia |
| Rekap invoice manual & rawan duplikasi | Monitoring invoice, validasi anti-duplikasi, dan jadwal bayar terintegrasi |
| Pembuatan laporan berulang dari banyak sumber | Dashboard & laporan manajemen otomatis |
| *Approval* tersebar di komunikasi terpisah | *Workflow approval* terdokumentasi di dalam sistem |

---

## 3. Manfaat Utama

### A. Bagi Perusahaan
- **Efisiensi Biaya Operasional**: menekan denda keterlambatan, mengoptimalkan biaya sewa/*maintenance*, mencegah pembayaran ganda, dan memperkuat posisi negosiasi dengan vendor.
- **Financial Control & Transparency**: monitoring biaya terpusat lintas entitas/*site*, *budget vs actual*, *cost per sqm*, dan histori kenaikan harga vendor.
- **Risk Management & Compliance**: mencegah izin dan asuransi kedaluwarsa, mengontrol masa berlaku kontrak sewa, menjaga keamanan dokumen legal, serta menyediakan *audit trail* untuk pemeriksaan internal/eksternal.
- **Asset Optimization**: memantau utilisasi ruang untuk mendukung keputusan efisiensi luas sewa, relokasi, atau konsolidasi cabang.
- **Management Decision Support**: data aktual terpusat untuk analisis tren biaya dan identifikasi lokasi dengan pengeluaran tinggi/tidak wajar.

### B. Bagi Karyawan Pengelola Properti
- Mengurangi beban pekerjaan administratif dan *human error*.
- Memberikan kejelasan prioritas harian (*My Worklist*: kontrak akan berakhir, invoice perlu diproses, dokumen belum lengkap, *approval* tertunda).
- Mempercepat koordinasi lintas divisi (*Finance, Procurement, Legal, Branch, Property Management*) melalui satu sumber data sesuai hak akses.
- Memudahkan evaluasi performa vendor secara objektif.
- Mendukung peningkatan kompetensi dari administrator menjadi *property management analyst* / *strategic asset manager*.

---

## 4. Dashboard Beban Kerja & Performa Tim (*Employee Workload & Performance*)

Untuk memperkuat aspek *People Productivity* dan *Human Capital Development*, `propmng` menyediakan visibilitas beban kerja secara objektif melalui modul `reporting-analytics`:
- Jumlah pekerjaan, kontrak, dan invoice yang ditangani setiap PIC.
- Jumlah *approval* yang tertunda dan *outstanding task*.
- Tingkat penyelesaian pekerjaan tepat waktu.
- Produktivitas pengelolaan per bulan untuk membantu perencanaan kapasitas tim.

---

## 5. KPI Keberhasilan (Usulan Awal)

Target berikut merupakan acuan awal (diadaptasi dari referensi praktik *Bank Property & Asset Management System*) dan perlu divalidasi dengan *baseline* aktual sebelum implementasi:

| KPI | Target Awal |
| :--- | :--- |
| Efisiensi biaya operasional properti | ≥ 2% |
| Monitoring *expiry* dokumen (izin, asuransi, kontrak) | 100% terdaftar |
| Pengingat kontrak default *(tetap dapat dikonfigurasi per modul)* | H-60 & H-30 |
| Kelengkapan data properti (*data completeness*) | ≥ 98% |
| Invoice tercatat di sistem | ≥ 98% |
| Pengurangan waktu pekerjaan administratif | ≥ 30% |
| *Approval* terdokumentasi di sistem | 100% |
| *Audit trail* transaksi sensitif | 100% |
