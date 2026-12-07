# Design brief: Trial Fetch (Android)

Pengganti DESIGN.md lama. Fokus: app harus terasa satu keluarga dengan web
(`trialfetch.pages.dev`) tapi lebih matang, dan tidak lagi pucat.

## Diagnosis: kenapa app terasa pucat

Dari screenshot app saat ini:

1. **Semua permukaan setipis dan senada.** Background, container, dan bar
   atas/bawah hampir satu nada cokelat-abu. Tidak ada garis tegas, tidak ada
   bayangan, tidak ada dot-grid. Web punya tepi keras dan kertas bertekstur;
   app hanya mewarisi warna tanpa "struktur"-nya.
2. **Pastel hanya muncul di satu tempat** (chip "Semua sumber" dan judul).
   Sisanya ink pucat di atas gelap. Token pastel ada, tapi tidak dipakai.
3. **Teks sekunder terlalu redup** (nama sumber, "Hal 0 dari 68", deskripsi
   pengaturan). Di layar HP luar ruangan nyaris hilang.
4. **Tidak ada titik fokus.** Tidak ada CTA merah, tidak ada tombol utama
   yang jelas. Beranda hanya kolom input dan daftar.
5. **Aturan lama terlalu membatasi.** "Tanpa card per baris", "tanpa chip
   dekoratif", "satu garis aksen pendek" membuat layar datar. Aturan itu
   dihapus di dokumen ini.

Masalah UX yang terlihat:

- Judul dobel: "Trial Fetch" di app bar, lalu "TrialFetch" di body. Sama di
  Pengaturan, Tersimpan, Riwayat, Unduhan (judul di bar dan di body).
- Chapter hanya tampil angka ("13", "22"), tanpa kata "Chapter".
- Riwayat menulis "Hal 0 dari 68 · 0%" padahal beranda bilang lanjut di 13.
  Data progres tidak konsisten antar layar.
- Cover kosong (Manhuahao) jadi lubang di grid dan baris. Tidak ada
  placeholder.
- Chip sumber terpotong di tepi kanan tanpa petunjuk bisa digeser.
- Empty state hanya satu kalimat abu. "Jeda semua" tampil padahal antrean
  kosong.
- Halaman pertama reader berisi iklan situs sumber (banner putih). Pembaca
  melihatnya sebagai bug.
- Pengaturan satu daftar panjang tanpa jangkar.

## Direction

Nama: **ledger berani** (web ledger, versi app).

Kertas krem / tinta gelap, tepi tegas, bayangan offset keras, CTA merah,
pastel yang benar-benar dipakai sebagai kode warna. Satu hal yang
diingat orang: **tombol dan kartu punya tepi dan bayangan offset**, seperti
stempel di buku catatan. Semua lainnya tenang.

> Catatan verifikasi: nilai border/bayangan web aku simpulkan dari
> `BrutalButton` dan identitas web. Cocokkan angka 2dp / 3dp di bawah dengan
> CSS `frontend/index.html` sebelum dikunci.

## Palette

Light / Dark. Token dasar tetap dari web, kontras dinaikkan.

| Peran | Light | Dark |
|---|---|---|
| Background (kertas) | `#F3EFE9` | `#1F1C1B` |
| Surface | `#FBF9F5` | `#2A2725` |
| Container | `#E4DFD6` | `#3C3835` |
| Ink (teks utama, tepi tegas) | `#2E2B28` | `#EDE7DC` |
| Teks sekunder | `#5E5953` | `#BDB6AB` |
| Tepi lembut | `#BFB8AC` | `#5A544E` |
| CTA merah | `#B03636` | `#C94444` |
| Teks di atas CTA | `#FFFFFF` | `#FFFFFF` |
| Error | `#B03636` | `#E86A6A` |

Dark background diturunkan ke `#1F1C1B` supaya surface `#2A2725` terpisah
jelas darinya. Sebelumnya `#262322` vs `#2F2C2A` selisihnya terlalu kecil,
itu sumber utama rasa pucat.

Pastel dipakai sebagai **kode makna**, bukan hiasan:

| Warna | Light | Dark | Dipakai untuk |
|---|---|---|---|
| Pink | `#F6C9DB` | `#E9A8C4` | Merek, filter aktif, bookmark |
| Biru | `#C3E4F5` | `#8FC8E4` | Aksi pencarian, progres baca |
| Kuning | `#FFEEA8` | `#E8D38A` | Chapter baru / belum dibaca |
| Hijau | `#BDE5C8` | `#6FA87F` | Sudah diunduh / selesai |
| Ungu | `#DBCBF0` | `#A88FC9` | Unduhan berjalan / antre |

Di light mode teks di atas pastel memakai Ink. Di dark mode juga Ink gelap
`#1F1C1B` di atas pastel dark (kontras >= 4.5:1).

Merek: wordmark dua warna, "Trial" pink dan "Fetch" ungu (dari logo T dan
F). Dipakai hanya di beranda dan splash.

Merah **hanya** untuk satu tombol utama per layar dan aksi destruktif.
Bukan untuk heading, tab, atau label.
Penyesuaian setelah review: CTA dilunakkan ke `#B85A5A` di kedua tema
(white text tetap 4.52:1) agar tidak terlalu menyala di tengah palet pastel.

## Surface dan struktur

Tiga tingkat, masing-masing punya tepi sendiri:

1. **Kertas** (background layar): warna kertas + dot-grid `bgDot` tipis
   (opasitas 6-8%, jarak 16dp). Hanya di background, tidak di dalam kartu.
2. **Kartu** (item yang berdiri sendiri: series, chapter, entri riwayat):
   surface, tepi 1.5dp warna Ink, radius 8dp. Bayangan offset 3dp, 3dp
   solid (Ink pada light, `#0F0D0C` pada dark). Tidak ada blur.
3. **Tombol aksi** (CTA, chip aktif): tepi 2dp Ink, bayangan offset 3dp.
   Saat ditekan, kartu bergeser ke posisi bayangan (translate 3dp, 3dp) dan
   bayangan hilang. Itu umpan balik tekan, menggantikan ripple.

Grup pengaturan tetap satu container tonal dengan tepi lembut (tanpa
bayangan) karena itu daftar, bukan item berdiri sendiri.

App bar dan bottom bar: surface + garis 2dp Ink di sisi dalam. Garis itu
yang memisahkan chrome dari konten, bukan beda nada tipis.

## Type

Font app saat ini memakai sistem sans. README menyebut aset **Baloo 2** dan
**Quicksand** di `res/`. Kalau sudah dipaket, pakai:

- **Baloo 2 SemiBold** untuk wordmark dan judul layar. Tebal, bulat, ramah.
- **Quicksand** untuk isi. Fallback: system sans.
- Judul CJK tetap font sistem (Noto Sans CJK). Beri `lineHeight` 1.3x.

Skala (sp): judul layar 28, judul seri 20, isi 16, label 14, caption 12.
Caption tidak boleh di bawah 12sp dan wajib teks sekunder baru (kontras
4.5:1). Angka sejajar pakai tabular figures.

## Shape dan density

Radius 4dp (field kecil), 8dp (kartu), 12dp (bottom sheet). Margin layar
16dp. Target sentuh minimum 48dp. Jarak dalam kartu 12dp, antar kartu 12dp,
antar grup 24dp.

## Judul dan navigasi

- **Satu judul per layar.** App bar menampilkan nama layar. Body tidak
  mengulang. Di Beranda app bar berisi wordmark merek, body langsung ke
  pencarian.
- Bottom bar: 5 tab tetap. Tab aktif = pill pink dengan ikon terisi dan
  label tebal; tab tidak aktif = ikon outline. Tanpa dua indikator.
- Tombol kembali hanya di layar dalam (detail, reader), bukan di tab utama.

## Layar

### Beranda

```
[ Trial Fetch (wordmark)                    Buka URL ]
[ Cari judul komik                            (biru) ]
 Sumber  [Semua][Baozimh][Manhua..]  <- fade di tepi kanan
 Lanjut baca
 [cover] Judul                         Chapter 13
         ▓▓▓▓░░░░░░░░  Hal 9 dari 68    [Lanjut]
```

- Tombol cari di kanan field berwarna biru, tepi tegas.
- Chip sumber: aktif = pink penuh + tepi + bayangan kecil; tidak aktif =
  tepi lembut. Tambahkan fade 24dp di tepi kanan sebagai petunjuk geser.
- "Lanjut baca" = kartu penuh. Tombol "Lanjut" merah di dalam kartu paling
  atas saja.
- Jika belum ada riwayat: empty state dengan ilustrasi sederhana dan satu
  tombol "Cari komik".

### Tersimpan

- Grid 2 kolom kartu, cover rasio 3:4, tepi + bayangan.
- Tombol "x" jadi ikon di sudut dengan area sentuh 48dp, konfirmasi lewat
  snackbar "Dihapus · Urungkan".
- Lencana kuning "N baru" di sudut cover bila ada chapter baru setelah
  "Cek update".
- Cover kosong: placeholder kertas dengan huruf pertama judul, warna
  pastel acak dari hash judul. Tidak boleh lubang kosong.
- "Cek update" jadi tombol sekunder dengan tepi, spinner saat berjalan.

### Detail series

- Header: cover, judul, sumber, jumlah chapter. Tombol "Lanjut" merah
  penuh lebar, di bawah header, selalu terlihat (sticky di bawah saat
  scroll).
- Ikon bookmark, buka web, muat ulang: baris ikon 48dp dengan label
  tooltip. Bookmark aktif = pink terisi.
- Sinopsis 3 baris + "Selengkapnya" (sudah ada, pertahankan).
- Daftar chapter: baris kartu ringan dengan "Chapter 13" (kata ditulis),
  judul chapter, status di kanan:
  - kuning titik = belum dibaca
  - biru bar = sedang dibaca
  - hijau centang = sudah diunduh
- Aksi "Pilih" masuk mode pilih dengan bar bawah "Unduh (N)" merah.

### Reader

- Halaman pembuka dari sumber yang hanya berisi iklan/banner situs
  (mis. banner putih Baozimh) disembunyikan opsional lewat pengaturan
  "Lewati halaman iklan". Default aktif untuk Baozimh.
- Bar atas dan bawah hanya muncul saat ketuk, hilang otomatis 3 detik.
- Slider halaman: tebal 6dp, jempol 20dp, warna biru.
- Mode (Webtoon/Halaman) jadi segmented control di sheet reader.

### Riwayat

- Entri = kartu dengan cover, judul, "Chapter 22 · Hal 9 dari 68".
- Progres **harus** sinkron dengan layar lain. "Hal 0 dari 68 · 0%" padahal
  sudah dibuka itu bug data, bukan desain. Simpan halaman terakhir saat
  reader ditutup.
- "Hapus semua" = tombol teks merah dengan dialog konfirmasi.

### Unduhan

- Ringkasan status jadi tiga penghitung berwarna: ungu "Berjalan", kuning
  "Antre", hijau "Selesai". Angka besar, label kecil.
- "Jeda semua" tersembunyi bila tidak ada tugas.
- Empty state: "Belum ada unduhan" + tombol "Pilih chapter dari
  Tersimpan".
- Item berjalan: kartu dengan bar ungu, "Hal 12 dari 68", tombol jeda dan
  batal.

### Pengaturan

- Pecah menjadi grup bertitik pink: Tampilan, Reader, Unduhan, Notifikasi,
  Data, Tentang.
- Setiap baris: judul 16sp, deskripsi 14sp teks sekunder (4.5:1), kontrol
  di kanan. Kontrol dropdown tampil sebagai tombol bertepi.
- Switch memakai biru (aktif) dengan tepi.
- Cadangan dan pulihkan data masuk grup Data dengan dua tombol berdampingan.

## Notifikasi

Ikon kecil monokrom TF. Judul = nama seri, isi = "Chapter N tersedia" atau
"Mengunduh Hal X dari Y". Warna aksen notifikasi pink (`setColor`). Progres
unduhan pakai bar progres bawaan.

## Motion

- Tekan kartu / tombol: geser ke posisi bayangan, 80ms.
- Pindah tab: fade 150-200ms.
- Chip aktif: bayangan muncul 120ms.
- Satu momen berkesan: saat unduhan chapter selesai, centang hijau
  "tercap" (scale 1.2 ke 1.0, 200ms).
- Hormati pengaturan animasi sistem (matikan semua kecuali fade).

## Copy

Kalimat sentence case, kata kerja aktif, konsisten.

- "Chapter 13", bukan "13".
- "Cari komik", "Simpan series", "Unduh (3)", "Lanjut".
- Error menyebut apa yang gagal dan apa yang bisa dilakukan, tanpa minta
  maaf: "Sumber tidak merespons. Coba lagi atau pilih sumber lain."
- Empty state mengajak bertindak, bukan sekadar menyatakan kosong.

## Accessibility

- Kontras teks >= 4.5:1 di semua surface, termasuk di atas container.
- Tepi tegas membantu pengguna dengan penglihatan rendah; jangan
  mengandalkan warna saja. Status chapter pakai ikon + warna.
- Semua ikon punya `contentDescription`. Area sentuh 48dp.
- Skala font sistem sampai 200% tidak memotong judul (maks 2 baris,
  ellipsis).

## Never

Tanpa emoji. Tanpa gradien. Tanpa blur atau bayangan lembut ala Material
(hanya bayangan offset keras). Tanpa merah selain CTA dan aksi destruktif.
Tanpa teks hardcode di layar (semua lewat `strings.xml`). Tanpa dua judul
dengan teks sama di satu layar. Tanpa lubang kosong untuk cover yang gagal
dimuat.

## Urutan pengerjaan yang disarankan

1. Token: warna baru, tepi, bayangan offset, `BrutalCard` dan
   `BrutalButton`.
2. App bar tunggal + bottom bar baru.
3. Tersimpan dan Beranda (paling terlihat).
4. Detail series + status chapter.
5. Unduhan, Riwayat (termasuk perbaikan progres).
6. Pengaturan.
7. Reader dan notifikasi.
