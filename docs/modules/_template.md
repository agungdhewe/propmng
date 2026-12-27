# Modul: <Nama Modul>

> **Catatan:** Salin file ini ke `docs/modules/<nama-modul>.md` dan hapus instruksi placeholder sebelum implementasi.

---

## 1. Tujuan & Ruang Lingkup
- Jelaskan tujuan bisnis modul ini dan kaitannya dengan tujuan utama di `docs/business-rules.md`.
- Jelaskan batasan ruang lingkup (*in-scope* dan *out-of-scope*).

---

## 2. Entitas, Relasi & Aturan Data
- Sebutkan entitas/tabel utama dan relasinya (termasuk keterkaitan ke **entitas perusahaan / `entity_id`** dan **`site_id`** bila relevan).
- Sebutkan *unique constraint* bisnis (misalnya kode unik per entitas, anti-duplikasi invoice).
- Tandai field yang melibatkan **multi-currency** (kode mata uang ISO 4217, nominal asli, kurs, nominal ekuivalen IDR) dan **luas/pengukuran** (`m²`).

| Field / Konsep | Tipe / Format | Wajib | Keterangan & Validasi |
| :--- | :--- | :---: | :--- |
| `<contoh_kode>` | string | Ya | Unik per entitas perusahaan |

---

## 3. Status & *State Machine*
Definisikan seluruh status yang valid beserta transisi yang diizinkan.

| Status Awal | Aksi / Event | Status Akhir | Syarat & Dampak |
| :--- | :--- | :--- | :--- |
| `DRAFT` | Submit | `ACTIVE` | Semua field wajib terisi |

---

## 4. Aturan Bisnis & Validasi
- Tuliskan aturan bisnis spesifik, perhitungan otomatis, validasi lintas field, dan pencegahan duplikasi.
- Contoh: tanggal akhir kontrak tidak boleh lebih awal dari tanggal mulai.

---

## 5. Kebijakan Penghapusan (*Soft Delete* / *Hard Delete*)
- **Kebijakan Utama**: *(Pilih & jelaskan: `soft delete` / `hard delete` / kondisional berdasarkan status)*
- **Aturan & Batasan**: *(Misal: data berstatus `DRAFT` boleh hard delete; data yang sudah direferensikan transaksi/sudah disetujui hanya boleh soft delete atau nonaktif)*
- **Dampak ke Data Terkait**: *(Relasi anak, file lampiran di RustFS, laporan historis)*

---

## 6. Pengingat (*Reminder*) & *Scheduled Job*
- **Konfigurasi Pengingat**: *(Apakah modul ini punya pengingat? Apa saja parameter yang bisa di-setting per modul/entitas, misal H-90/H-60/H-30?)*
- **Penerima Notifikasi**: *(Role/PIC terkait)*
- **Job Terjadwal**: *(Deskripsi tugas periodik yang wajib memakai distributed lock)*

---

## 7. Audit Trail
- Daftarkan operasi sensitif yang **wajib** mencatat audit trail (create/update/delete, perubahan nilai finansial, perubahan status, approval, void, dll.).
- Tentukan data penting yang perlu disimpan pada log audit (pelaku, waktu, aksi, nilai sebelum & sesudah, alasan bila diperlukan).

---

## 8. Hak Akses (*RBAC* & Cakupan Data)

| Role | Create | Read | Update | Delete / Void | Approve | Cakupan Data |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `<ROLE>` | Ya/Tidak | Ya/Tidak | Ya/Tidak | Ya/Tidak | Ya/Tidak | Per entitas / per site / semua |

---

## 9. Lampiran / Dokumen (RustFS)
- Sebutkan jenis dokumen/file yang diunggah (jika ada), format MIME yang diizinkan, batas ukuran maksimal, serta apakah bersifat wajib/opsional.

---

## 10. Integrasi & Endpoint
- **Backend `frontend`**: daftar fitur/endpoint UI utama dan nama file modular (`views/menus/<namaMenu>.html` & `js/menus/<namaMenu>.js`).
- **Backend `openapi`**: *(Jika diekspos ke eksternal, rujuk ke definisi di `shared-contracts/openapi.yaml`.)*
