# Business Rules & Domain Design — Property Management (`propmng`)

Dokumen ini berisi gambaran umum sistem, tujuan bisnis, aturan bisnis inti, urutan alur kerja (*workflow*), serta daftar modul pada aplikasi **Property Management (`propmng`)**.

Detail aturan bisnis untuk masing-masing modul didefinisikan secara terpisah di `docs/modules/<nama-modul>.md`.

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

| Modul | Deskripsi Singkat | Dokumen Detail |
| :--- | :--- | :--- |
| *(akan dilengkapi bertahap)* | *(contoh: Site & Ruang, Aset, Kontrak Sewa, Legal & Perizinan, Asuransi, Maintenance & Vendor, Invoice & Pembayaran, Inspeksi)* | `docs/modules/<nama-modul>.md` |

---

## 4. Urutan Input & Alur Kerja Utama

*(Akan dilengkapi seiring pendefinisian masing-masing modul di `docs/modules/`.)*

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

### F. Hak Akses (*Role* & Cakupan Data)
- *(Akan dilengkapi dengan daftar role pengguna, matriks izin per modul, serta aturan cakupan akses per entitas/site.)*
