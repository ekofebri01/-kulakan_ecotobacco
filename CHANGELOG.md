# Changelog Eco Tobacco

## v6.4 (Build 36) — 23 Des 2026
**Peningkatan Akurasi Engine Scan Nota 100% Offline**

### What's New
- **Deteksi Orientasi Otomatis 90°/270°/180°**: Pemindai nota kini otomatis memutar foto yang tersimpan miring atau menyamping tanpa metadata EXIF (memprioritaskan rotasi 90°/270° untuk foto *landscape*) dan berhenti lebih awal begitu ditemukan hasil dengan hitungan total yang cocok.
- **Mode Khusus Nota Thermal Berbayang & Tinta Pudar**: Menambahkan jalur cadangan kontras lokal lebih rapat disertai penajaman teks tipis agar nota di bawah bayangan kamera tetap terbaca jelas 100% offline.
- **Pembacaan Desimal & Penanda Cek Ulang Lebih Akurat**: Memperluas toleransi salah baca simbol `Rp` dan angka desimal pudar (seperti `.5` maupun `0.5`), memperbaiki format desimal pada pesan validasi matematis, serta tetap menandai setiap item yang meragukan untuk pengecekan manual beserta info rotasi otomatis di laporan scan.

---

## v6.3 (Build 35) — 22 Des 2026
**Popup Mengambang Mandiri dari Kartu Widget**

### What's New
- **Akses Instan Tanpa Membuka Aplikasi Penuh**: Mengetuk kartu **Kulakan**, **Rencana**, atau **Katalog Stok** pada widget layar utama kini langsung membuka jendela popup mengambang mandiri di atas wallpaper tanpa melewati layar pembuka (*splash screen*) atau membuka aplikasi penuh.
- **Tiga Tampilan Popup Terpisah & Kembali ke Beranda HP**: Popup **Rekap Kulakan** menampilkan filter periode cepat, ringkasan, dan daftar transaksi per tanggal; popup **Rencana Kulakan** menyediakan daftar rencana dan ceklist interaktif kontras tinggi untuk mencentang item langsung; popup **Katalog Stok** dilengkapi pencarian cepat, filter kategori, harga, dan penanda stok rendah. Tombol *Kembali*, ikon *X*, atau ketuk di luar popup langsung kembali ke layar utama HP sambil menyinkronkan angka widget secara otomatis saat data berubah.

---

## v6.2 (Build 34) — 20 Des 2026
**Widget Unik Tiket Nota Sobek Kaca Semi-Transparan**

### What's New
- **Siluet Tiket Nota Sobek di Semua Ukuran Widget**: Seluruh ukuran widget layar utama (*Tiny*, *Compact*, *Medium*, dan *Dashboard*) kini berdesain tiket nota sobek dengan tepi bergerigi, takik setengah lingkaran tembus wallpaper, serta garis sobek putus-putus (*horizontal* pada Dashboard/Medium/Tiny dan *vertikal* pada Compact).
- **Material Kaca Semi-Transparan & Pratinjau Langsung**: Permukaan widget dan kartu metrik di dalamnya memakai nuansa kaca *frosted* tembus pandang dengan kilau tepi tipis agar tetap terbaca tajam di berbagai wallpaper, lengkap dengan pratinjau langsung yang selaras di **Pengaturan > Kustomisasi Widget Layar Utama**.

---

## v6.1 (Build 33) — 12 Des 2026
**Tumpukan Kartu Total Kulakan Bulanan Geser Kiri-Kanan**

### What's New
- **Kartu Total Kulakan Bulanan Geser Kiri-Kanan**: Kartu ringkasan total kulakan di Beranda kini berformat tumpukan kartu interaktif yang dapat digeser (*swipe*) ke kiri untuk melihat bulan sebelumnya dan ke kanan untuk bulan berikutnya, lengkap dengan animasi transisi kedalaman (*scale & alpha*) yang halus serta indikator titik posisi bulan.

---

## v6.0 (Build 32) — 12 Des 2026
**Pemisah Grup Sticky Rekap Kulakan, Ceklist Kontras Tinggi, & Input Rencana Ringkas**

### What's New
- **Pemisah Grup Sticky di Rekap Kulakan**: Daftar transaksi kini otomatis terkelompok dengan *sticky header* yang menempel di atas saat digulir—per tanggal (lengkap dengan penanda *Hari Ini* & *Kemarin*) pada tampilan Harian, Mingguan, dan Bulanan, serta per bulan pada tampilan Tahunan dan All Time—beserta jumlah transaksi dan subtotal belanja (`Rp`).
- **Kotak Ceklist Lebih Jelas di Detail Rencana Kulakan**: Kotak ceklist yang belum dicentang kini memakai latar isi lembut dan garis tepi kontras tinggi agar mudah terlihat di tema gelap maupun terang, sementara item yang sudah dicentang tampil dengan centang solid kontras tinggi, sorotan kartu, dan lencana *Sudah Dibeli*.
- **Tombol Tunggal Input Rencana Cepat Widget**: Menghapus tombol ganda di dalam form tambah rencana widget dan menyatukannya menjadi satu tombol `+ Daftar` / `Perbarui` di bar bawah yang tetap aman di atas keyboard.

---

## v5.9 (Build 31) — 12 Des 2026
**Penyempurnaan Backup Menyeluruh & Form Anti-Tertutup Keyboard**

### What's New
- **Backup Menyeluruh Tanpa Data Tertinggal**: Menyempurnakan alur pencadangan dan pemulihan (lokal JSON, auto-backup, dan cloud) agar seluruh data transaksi, master produk, kategori, rencana kulakan beserta itemnya, satuan kustom, dan pengaturan widget ikut tersimpan utuh.
- **Tombol Tambah ke Daftar Tetap Terlihat di Atas Keyboard**: Menyematkan tombol aksi tambah daftar/perbarui dan simpan di bar bawah Input Kulakan serta Input Rencana Cepat (widget) agar tetap dapat diketuk tanpa perlu menutup keyboard terlebih dahulu.
- **Penutupan Keyboard Otomatis & Jarak Layar Rapi**: Menyempurnakan seluruh input di layar Pengaturan, Editor Widget, Dialog Rencana Belanja, dan Input Cepat agar tombol *Done / Cari* langsung menutup keyboard dengan tata letak bebas tumpang tindih.

---

## v5.8 (Build 30) — 12 Des 2026
**Migrasi App ID `com.ekofebri.ecotobacco` & Sinkronisasi Firebase**

### What's New
- **App ID Baru Siap Play Console**: Identitas paket aplikasi resmi diubah ke `com.ekofebri.ecotobacco` (dengan skema auth dan action refresh widget yang diselaraskan) tanpa mengubah struktur kode internal.
- **Registrasi Firebase Proyek Existing**: Konfigurasi klien Firebase dan fallback otentikasi/Firestore diperbarui agar `com.ekofebri.ecotobacco` tetap terhubung ke proyek Firebase yang sama beserta pengaman workflow GitHub Actions agar secret lama tidak menimpa konfigurasi baru.
- **Semua Fitur Tetap Utuh 100%**: Input kulakan 1 halaman, OCR nota cetak & tulisan tangan offline, master produk, rencana kulakan, laporan, export CSV/PDF/gambar, backup lokal & cloud, widget beranda, dan pembaruan otomatis GitHub tetap berfungsi lengkap.

---

## v5.7 (Build 29) — 12 Des 2026
**Input Kulakan 1 Halaman & Perbaikan Form Anti-Tertutup Keyboard**

### What's New
- **Input Kulakan 1 Halaman Tanpa Scroll**: Merombak tata letak Input Kulakan agar scan nota (kamera & galeri), tanggal, supplier, produk, satuan, jumlah, harga, tombol tambah daftar, dan total simpan muat rapi dalam satu layar, lengkap dengan modal *Daftar Barang* dan *Debug OCR* di bilah atas.
- **Semua Form & Dialog Anti-Tertutup Keyboard**: Memperbaiki dialog edit hasil scan nota, edit transaksi & edit massal laporan, tambah/edit produk, kelola satuan, rencana kulakan, widget input cepat, dan dialog pengaturan agar kolom isian otomatis tergulir jelas sementara tombol aksi tetap menempel di atas keyboard.
- **Kepatuhan Sistem Android & Stabilitas**: Menambahkan dukungan `OnBackInvokedCallback` pada manifest aplikasi untuk menghilangkan peringatan navigasi kembali serta menyempurnakan stabilitas antarmuka.

---

## v5.6 (Build 28) — 12 Des 2026
**Scanner Nota Miring & Pengenalan Tulisan Tangan Offline**

### What's New
- **Pengenalan Tulisan Tangan Offline (Nota Cetak + Catatan Pulpen)**: Pemindai kini otomatis mendeteksi area tinta pulpen (terutama tambahan item dan revisi grand total di bawah footer struk), menghapus garis bawah penjumlahan, menebalkan goresan tipis, dan melakukan *upscale* lokal agar terbaca lebih jelas tanpa koneksi internet.
- **Pelurusan Struk Miring & Normalisasi Bayangan**: Menambahkan kompensasi kemiringan otomatis (*deskew*), pemerataan bayangan kertas lokal, serta perbaikan posisi kolom harga yang bergeser pada nota kasir 2-baris maupun tulisan tangan (`l kg`, `i kg`, `1kq`, hingga angka merek seperti `8`).
- **Penandaan & Verifikasi Item Perlu Dicek**: Dialog hasil scan kini menyorot item catatan pulpen atau hasil berkeyakinan rendah dengan filter **Perlu Dicek**, lencana *Tulisan Tangan*, saran koreksi produk database satu ketukan, dan tombol konfirmasi **Sudah Benar**.

---

## v5.5 (Build 27) — 11 Des 2026
**Kustomisasi Widget Layar Utama & Penyempurnaan Pengaturan Tanpa Duplikasi**

### What's New
- **Editor & Pratinjau Langsung Widget**: Kini bisa mengedit tampilan widget layar utama lewat **Pengaturan > Data & Widget**—mulai dari mengubah nama toko di widget, memilih periode nominal kulakan (*Hari Ini*, *Minggu Ini*, *Bulan Ini*, atau *Semua*), memilih preset tata letak cepat, hingga menampilkan atau menyembunyikan kartu kulakan, detail transaksi/kg, rencana, katalog stok, tombol aksi cepat, badge periode, dan tombol segarkan.
- **Layar Pengaturan Penuh & Tanpa Fitur Ganda**: Tampilan Pengaturan kini dibuka penuh dari tepi ke tepi dengan tata letak kartu rapi tanpa judul terpotong, menyatukan *Preset Tema Cepat* dan *Mode Dasar Tampilan* ke dalam satu panel **Mode & Preset Tema**, serta menghilangkan banner status dan sinkronisasi cloud ganda.

---

## v5.4 (Build 26) — 03 Des 2026
**Percepatan Unduhan Update GitHub (Multi-Chunk Paralel & IPv4-First)**

### What's New
- **Unduhan Paralel Multi-Bagian (*Multi-Chunk HTTP Range*)**: Pengunduhan APK pembaruan dari GitHub kini memecah file menjadi hingga 4 koneksi TCP HTTP/1.1 paralel secara bersamaan untuk menembus batasan kecepatan per-koneksi pada server CDN GitHub, lengkap dengan penyangga I/O 128 KB dan *auto-retry* per bagian bila sinyal terputus.
- **Prioritas Rute IPv4 & Pengecekan Web Paralel**: DNS otomatis memprioritaskan IPv4 agar koneksi awal ke CDN GitHub tidak tersendat pada jaringan seluler, pengecekan rilis cadangan berjalan paralel dua kali lebih cepat, serta integritas header APK terverifikasi otomatis sebelum instalasi dimulai.

---

## v5.3 (Build 25) — 03 Des 2026
**Penyatuan Pipeline Scanner Nota Tunggal**

### What's New
- **Satu Mesin Scanner Nota Terpadu**: Menyatukan seluruh jalur pemindaian kamera dan galeri melalui `ReceiptScannerManager` dan `OcrEngine` serta menghapus duplikasi scanner lama (`LocalScanner` dan `OcrHelper`) agar kamera dan galeri memakai pra-pemrosesan gambar, dual-pass OCR, dan parser nota terbaru secara konsisten.
- **Pemrosesan Tunggal Lebih Efisien**: Parsing teks nota kini dijalankan dalam satu kali proses terpadu tanpa pengulangan ganda, menggunakan satu model data hasil scan (`ScannedReceiptResult`) di seluruh layar Input Kulakan dan Rencana Kulakan.

---

## v5.2 (Build 24) — 03 Des 2026
**Peningkatan Akurasi Scanner Nota Offline (Anti Coretan, Struk Miring, & Fuzzy DB)**

### What's New
- **Pra-pemrosesan Gambar Nota & Penekan Coretan Pulpen**: Foto nota kini otomatis ditingkatkan kontrasnya (termasuk tinta thermal pudar), dikoreksi rotasi EXIF-nya, dan coretan centang pulpen berwarna di samping nominal diredam sebelum dibaca OCR, lengkap dengan dual-pass fallback.
- **Parser Nota Grosir Lebih Tahan Typo & Struk Miring**: Mendukung nota 2-baris dengan campuran koma-titik ribuan (`133,000` & `Rp 133.000`), membersihkan simbol sisa centang di ujung baris, menyatukan kolom subtotal pada struk agak miring, dan menyaring baris tanggal/jam/kode struk (`No.0-xxxx`) agar tidak masuk sebagai barang.
- **Auto-Koreksi Nama Produk dari Database (*Fuzzy Matching*)**: Hasil scan dengan typo ringan otomatis dicocokkan ke master produk di database beserta satuan bakunya tanpa tertukar angka varian (seperti `12` vs `16`), ditambah peringatan otomatis jika harga berbeda jauh dari database.

---

## v5.1 (Build 23) — 27 Nov 2026
**Perbaikan Deteksi Update GitHub Anti Rate-Limit (HTTP 403)**

### What's New
- **Fallback Otomatis GitHub Web Releases**: Pemeriksaan pembaruan kini otomatis beralih ke halaman rilis web GitHub & feed `releases.atom` saat GitHub API terkena batas kuota IP jaringan (HTTP 403 / 429), sehingga update tetap terdeteksi lancar di jaringan seluler maupun Wi-Fi bersama.
- **Penyelarasan Repository Bawaan**: Target repository bawaan dan placeholder pengaturan kini otomatis diarahkan ke `ekofebri01/-kulakan_ecotobacco` beserta pembersihan URL `.git`.

---

## v5.0 (Build 22) — 27 Nov 2026
**Perombakan UI Beranda & Input Kulakan, serta Dialog Tambah Produk 1 Halaman**

### What's New
- **Desain Baru Beranda Hijau Mint**: Tampilan Beranda dirombak lebih bersih dan modern dengan kartu total kulakan bulanan zamrud, statistik transaksi & varian produk, kartu status Cloud Sync, Navigasi Cepat ringkas (*Input Kulakan* & *Rencana Baru* tanpa kartu ganda), serta bilah navigasi bawah mengambang dengan tombol Pindai di tengah.
- **Tampilan Baru Input Kulakan**: Halaman Input Kulakan kini tampil lebih rapi dengan kartu Scan Nota Otomatis OCR (Pindai & Galeri), ringkasan nota langsung, chip pengepul tersusun rapi, pilihan satuan unit cepat, dukungan pecahan `0,5`, serta bilah total & simpan di bagian bawah.
- **Tambah Produk Baru 1 Halaman Tanpa Scroll**: Dialog tambah produk di menu Database kini lebih lebar dan ringkas sehingga seluruh kolom input, chip sub kategori, estimasi laba, satuan beli/jual, dan tombol Simpan tampil lengkap dalam satu layar.
- **Bagikan Rencana Kulakan Lebih Ringkas**: Menghilangkan pemilih sub kategori pada dialog bagikan rencana kulakan agar daftar belanja lebih cepat disalin dan dibagikan.

---

## v4.9 (Build 21) — 26 Nov 2026
**Kustomisasi Tema Lengkap, Pengaturan Slide, Updater In-App Beranimasi, & Perbaikan Cloud Backup**

### What's New
- **Kustomisasi Tema Lengkap & Pratinjau Langsung**: Tersedia 7 preset tema pilihan, 5 mode tampilan (termasuk *Cyber* & *AMOLED*), pemilih warna RGB/Hex untuk warna aksen, latar belakang, dan teks, serta slider ukuran font, padding, tinggi tombol, radius sudut, dan sakelar latar *Matrix* di layar utama.
- **Jendela Pengaturan Slide ke Kiri**: Layar Pengaturan kini muncul sebagai panel mengambang yang bergeser dari kanan ke kiri lengkap dengan pratinjau layar utama di balik layar dan gestur geser kanan untuk menutup.
- **Perbaikan Logo Aplikasi & Layar Splash**: Ikon aplikasi adaptif dan logo layar splash diperbarui agar tampil bersih, proporsional, dan menyatu tanpa bingkai latar hijau.
- **Unduh & Instalasi Update In-App Beranimasi**: Proses pembaruan aplikasi kini berjalan penuh di dalam aplikasi, mulai dari animasi unduh APK lengkap dengan persentase dan kecepatan unduh hingga pemasangan langsung beranimasi via *PackageInstaller*.
- **Perbaikan Daftar & Hapus Backup Cloud**: Menghilangkan duplikasi entri pada pemilih backup cloud serta memperbaiki fungsi hapus per file dan hapus semua agar bersih di cloud maupun penyimpanan lokal.
- **Rekap Kulakan Urut Terbaru & Filter Default**: Daftar riwayat kulakan kini otomatis mengurutkan tanggal terbaru di paling atas, ditambah pengaturan tampilan periode default (*Harian*, *Mingguan*, *Bulanan*, *Tahunan*, atau *All Time*).
- **Simpan Satuan Baru di Edit Transaksi**: Satuan baru yang ditambahkan saat mengedit transaksi satuan maupun edit massal kini otomatis tersimpan ke daftar satuan dan basis data.

---

## v4.8 (Build 20) — 26 Nov 2026
**Penyelarasan Satuan Database, Tanggal Nota, Kamera Cepat, & Persistensi Login Cloud**

### What's New
- **Penyelarasan Satuan Database Hasil Scan**: Setiap barang hasil ekstraksi nota otomatis mencocokkan satuan dengan produk di database (lengkap dengan badge status DB), serta menyediakan input satuan dan tombol chip cepat (*pack*, *slop*, *bal*, *kg*, *ons*, *pcs*) pada mode edit agar database tidak tertimpa nilai default.
- **Deteksi & Tampilan Tanggal Nota**: Dialog *Hasil Ekstraksi Nota* kini menampilkan baris **Tanggal Nota** lengkap dengan badge *Terdeteksi / Hari Ini* dan opsi pemilih tanggal (*DatePickerDialog*) interaktif sebelum transaksi disimpan.
- **Pindai Langsung Buka Kamera**: Mengetuk tombol *Pindai* di layar Input Kulakan kini langsung membuka kamera scanner nota tanpa melewati halaman perantara, dengan pemrosesan OCR otomatis saat gambar tertangkap.
- **Akses Galeri 1-Klik**: Tersedia tombol Galeri cepat di sebelah tombol Pindai dan di dalam scanner untuk memilih foto nota dari HP.
- **Persistensi Login Cloud & Inisialisasi Firebase**: Sesi login akun Cloud disimpan permanen di penyimpanan lokal (`SharedPreferences`), dan `FirebaseApp` diinisialisasi sejak aplikasi berjalan (`Application.onCreate`), sehingga akun tetap aktif dan tidak logout saat aplikasi ditutup lalu dibuka kembali.

---

## v4.7 (Build 19) — 25 Nov 2026
**Rombak Input Kulakan Multi-Item & Scanner Nota Galeri**

### What's New
- **Input Kulakan Banyak Barang Sekaligus**: Rombak total form input manual menjadi satu kartu terpadu dengan daftar keranjang (*multi-item*) sebelum disimpan dalam satu transaksi.
- **Kuantitas & Harga Ringkas + Dukungan 0,5**: Kolom jumlah dan harga modal kini tersusun berdampingan lebih compact dengan tombol cepat pecahan `0,5` dan pengatur `±0,5`.
- **Scan Nota dari Galeri HP**: Tambahan tombol **Galeri** (Android Photo Picker tanpa izin penyimpanan) di layar AI Scanner Nota untuk memindai foto atau screenshot struk yang tersimpan di perangkat.
- **Pemandu Crop Visual & Akurasi OCR**: Overlay garis pemandu crop untuk menyejajarkan nota sebelum dipindai serta toleransi pembacaan mata uang struk thermal (`Rd`, `Ro`, `Rb`).
- **Popup Otomatis What's New**: Menampilkan sorotan fitur baru secara otomatis saat membuka versi terbaru, plus akses riwayat lengkap di Pengaturan.

---

## v4.6 (Build 18) — 23 Nov 2026
**Pembaruan GitHub Updater & Scanner Nota Modular**

### What's New
- **In-App GitHub Auto-Update lebih andal**: Versi pemeriksaan otomatis kini tersinkronisasi langsung dengan `BuildConfig.VERSION_NAME`, tanpa cek ganda saat startup, serta menghormati toggle *Auto-cek saat aplikasi dibuka*.
- **Validasi Release Asset & Izin Instalasi**: Memastikan GitHub Release memiliki file `.apk` sebelum mengunduh (jika belum ada, tersedia tombol untuk membuka halaman rilis di browser) dan menjaga dialog siap pasang saat izin *Sumber Tidak Dikenal* dibuka.
- **OCR & Receipt Parser Modular**: Pemisahan modul scanner (`OcrEngine`, `ReceiptParser`, `ReceiptScannerManager`) dengan dukungan nota kasir 2-baris & 1-baris Indonesia, normalisasi typo OCR, serta validasi `qty × harga satuan ≈ total`.
- **What's New & Changelog In-App**: Riwayat pembaruan kini dapat dibaca langsung dari menu Pengaturan.

---

## v4.5 (Build 17)
**Peningkatan LocalScanner & Pembersih Cache APK**

- Membaca format harga Rupiah Indonesia dan mendeteksi jumlah serta satuan barang.
- Mengabaikan baris total/pembayaran dan memanfaatkan posisi bounding box teks OCR.
- Menambahkan penanda `needsReview` untuk item hasil scan yang meragukan.
- Pembersihan otomatis file installer APK lama di cache agar penyimpanan tetap lega.
