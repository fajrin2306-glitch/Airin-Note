# Airin Note

Aplikasi catatan prompt Android. Catatan tersimpan lokal di HP (tanpa server).

## Fitur
- Daftar catatan prompt
- **Full Prompt**: lihat semua bagian berurutan dipisah baris kosong (read-only) + tombol **Salin Semua**
- **Edit**: tombol **Tambah Bagian Prompt**, tiap bagian terbagi **Header** dan **Isi** yang ditulis sendiri (contoh header: `Negative Prompt`), bisa hapus bagian, ada pratinjau full prompt
- Tambah/hapus catatan, judul catatan

## Build APK (GitHub Actions)
Workflow belum terpasang. Buat file `.github/workflows/build-apk.yml` dari isi
`workflow-build-apk.yml` di repo ini, commit, lalu build jalan otomatis.
Hasilnya di tab **Actions** > run terbaru > **Artifacts** > `AirinNote-debug-apk`.
