# Design brief: Trial Fetch

## Purpose
Pembaca komik membuka satu series, memilih chapter, lalu membaca. Sering dipakai satu tangan, di dalam dan di luar ruangan, terang dan gelap.

## Direction
Name: ledger-utility, light-first with a designed dark scheme. Satu aksen biru (brand yang sudah dipilih pengguna), bukan default ungu/indigo.

## Palette
Accent `#1565C0` terang / `#8AB4F8` gelap — dipakai hanya untuk aksi utama, state aktif, dan angka kunci.
Neutral: background `#FBFBFD` / `#0F1115`, surface `#FFFFFF` / `#181B21`, container `#F0F2F6` / `#242832`, teks `#1A1C20` / `#E8EAF0`, sekunder `#5D6472` / `#A6ADBC`.
Status: error `#B3261E` / `#F2B8B5`.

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
