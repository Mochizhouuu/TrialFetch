# Design brief: Trial Fetch

## Purpose
Pembaca komik membuka satu series, memilih chapter, lalu membaca. Sering dipakai satu tangan, di dalam dan di luar ruangan, terang dan gelap.

## Direction
Name: web-pastel ledger. Samakan identitas visual dengan Trial Fetch web: kertas krem, tinta gelap, CTA merah, dan chip pastel. Dipilih karena pengguna ingin aplikasi dan web terasa satu keluarga.

## Palette
Diambil dari token CSS web (`frontend/index.html`):
- Background `#F3EFE9` / `#262322`; surface `#FBF9F5` / `#2F2C2A`; container `#E4DFD6` / `#3C3835`.
- Teks `#3A3733` / `#D8D2C8`; sekunder disetel ke `#5E5953` / `#A8A198` agar 4.5:1 juga di atas container (nilai CSS asli 4.1:1 / 3.8:1).
- `colorScheme.primary` = tinta `#3A3733` / `#D8D2C8` (judul, tab aktif, teks aksen).
- CTA hanya tombol aksi utama: merah `#B03636` / `#A83232` dengan teks putih (web: `--cta-red`), lewat `ExtraColors.red` / `BrutalButton`. Merah TIDAK dipakai untuk heading, tab, atau label grup.
- Pastel: pink `#F6C9DB` / `#E9A8C4`, blue `#C3E4F5` / `#8FC8E4`, yellow `#FFEEA8` / `#E8D38A`, green `#BDE5C8` / `#6FA87F`, purple `#DBCBF0` / `#A88FC9`.
- Pastel harus TERLIHAT, bukan hanya token: judul aplikasi pink di dark (ink di light, seperti web), chip sumber aktif pink, tombol ikon pencarian biru, switch biru, titik grup pengaturan pink, dan dot-grid latar dari `bgDot`. Merah tetap hanya CTA.
- Status: error `#B03636` / `#E86A6A`.

## Type
System sans, scale Material3. Dua weight per layar: regular untuk isi, semibold untuk penekanan. Angka memakai tabular figures bila sejajar.

## Shape and density
Radius 4dp (field/chip), 8dp (container), 12dp (sheet). Baris 48–56dp. Margin layar 16dp.

## Layout rules
Satu edge kiri. Grup memakai satu container tonal; baris polos di dalamnya. Kartu hanya untuk item yang berdiri sendiri. Jarak dalam grup 8–12dp, antar grup 24dp.

## Motion
Tekan: ripple singkat. Pilihan berubah: fade 150–200ms. Hormati `prefers-reduced-motion` / sistem.

## Signature
Satu garis aksen pendek di atas label grup, ditambah angka status yang menonjol di kanan baris.

## Never
Tanpa emoji, tanpa gradien, tanpa dua aksen, tanpa chip dekoratif, tanpa card per baris, tanpa teks hardcode di layar.
