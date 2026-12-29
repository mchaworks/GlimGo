<p align="center">
  <img src="docs/hero.svg" width="800" alt="GlimGo. Catat setiap perjalananmu. Touring, lari, dan sepeda dalam satu aplikasi Android.">
</p>

<p align="center">
  <img src="docs/chips.svg" width="520" alt="Android 8.0+, Kotlin, Jetpack Compose, Material 3 Expressive">
</p>

**GlimGo** adalah aplikasi Android berbahasa Indonesia untuk merekam perjalanan motor dan mobil, lari, jalan kaki, hiking, serta sepeda. Rute, statistik, garasi, dan perkiraan bensin ada dalam satu tempat.

<p align="center"><img src="docs/wave.svg" width="800" alt=""></p>

## <img src="docs/s1.svg" width="26" alt=""> Jenis aktivitas

<p align="center">
  <img src="docs/aktivitas.svg" width="640" alt="Touring, Lari, Jalan kaki, Hiking, Sepeda, Lari trail">
</p>

## <img src="docs/s2.svg" width="26" alt=""> Fitur

<p align="center">
  <img src="docs/nav.svg" width="640" alt="Navigasi aplikasi: Beranda, Riwayat, Gas, Statistik, Garasi">
</p>

### Rekam aktivitas

- Perekaman GPS dengan tombol jeda dan lanjut, berjalan sebagai layanan latar depan.
- Jarak, waktu, kecepatan rata-rata, waktu bergerak dan berhenti, serta tanjakan.
- Pace, split per kilometer, dan rolling 1 km terbaik untuk lari.
- Indikator kesiapan dan kekuatan sinyal GPS.

### Navigasi

- Cari tempat, atau tahan lama sebuah titik di peta.
- Petunjuk belokan di layar dan peringatan saat keluar dari rute.
- Rute motor diutamakan menghindari tol dan jalan raya besar.
- Pintasan ke SPBU, rumah makan, bengkel, dan masjid.
- Bagikan lokasi dari Google Maps ke GlimGo, atau lanjutkan navigasi di Google Maps.

### Riwayat dan statistik

- Grafik mingguan dan aktivitas terakhir di beranda.
- Saring riwayat menurut waktu, jenis, dan sumber data.
- Total jarak, trip terjauh, kecepatan puncak, KM tercepat, dan sebaran aktivitas.

### Garasi dan bensin

- Simpan beberapa motor dan mobil, lalu pilih kendaraan utama.
- Riwayat dan statistik motor dipisah dari mobil.
- Perkiraan pemakaian BBM dan sisa jarak tempuh.

### Sinkronisasi dan data

- Impor sesi olahraga lewat **Health Connect**, misalnya dari Mi Fitness.
- Simpan atau bagikan rute sebagai **GPX**.
- Cadangkan profil, kendaraan, dan aktivitas ke satu berkas JSON, lalu pulihkan kapan saja.

## <img src="docs/s3.svg" width="26" alt=""> Bagikan aktivitas

Tersedia sepuluh desain yang diekspor sebagai PNG berlatar transparan.

<p align="center">
  <img src="docs/stiker.svg" width="640" alt="Contoh stiker: Pil, Pil rute, Chip tumpuk, Cap cookie, Patok mini">
</p>

| Layar penuh | Stiker |
|---|---|
| Jejak pelari | Pil |
| Patok kilometer | Cap cookie |
| Tiket perjalanan | Chip tumpuk |
| Angka raksasa | Patok mini |
| Puncak tanjakan | Pil rute |

<sub>Gambar di halaman ini adalah ilustrasi dari elemen aplikasi, dengan angka contoh. Di Android 12 ke atas, warna aplikasi mengikuti wallpaper.</sub>

<p align="center"><img src="docs/wave.svg" width="800" alt=""></p>

## <img src="docs/s1.svg" width="26" alt=""> Pasang

1. Buka tab [**Actions**](../../actions/workflows/build.yml) dan pilih build terbaru yang berhasil.
2. Unduh artefak **GlimGo-apk**, lalu ekstrak.
3. Pasang APK di perangkat Android 8.0 atau lebih baru.

> [!IMPORTANT]
> Pindah dari versi lama (`id.touring.app`)? Versi baru terpasang sebagai aplikasi terpisah. Di aplikasi lama, pilih **Ubah profil → Simpan cadangan**, lalu **Pulihkan data** di aplikasi baru.

## <img src="docs/s2.svg" width="26" alt=""> Build dari source

Butuh JDK 17, Gradle 9.4.1, dan Android SDK (compileSdk 37.1). Proyek ini tidak menyertakan `gradlew`.

```bash
git clone https://github.com/mchaworks/GlimGo.git
cd GlimGo
gradle testDebugUnitTest
gradle assembleRelease
```

APK tersimpan di `app/build/outputs/apk/release/`. Font Fredoka diunduh otomatis saat build pertama.

> [!NOTE]
> Build rilis ditandatangani dengan debug key, jadi belum layak diterbitkan ke toko aplikasi.

### Struktur proyek

```text
app/src/main/java/glim/toursport/app/   kode aplikasi
app/src/main/res/                       ikon, warna, splash
app/src/test/                           unit test
.github/workflows/build.yml             build APK otomatis
docs/                                   gambar README
```

## <img src="docs/s3.svg" width="26" alt=""> Izin dan privasi

| Izin | Kegunaan |
|---|---|
| Lokasi | Merekam rute dan navigasi |
| Notifikasi | Menampilkan status perekaman |
| Health Connect | Membaca olahraga, jarak, detak jantung, tanjakan, dan riwayat |
| Internet | Peta, pencarian tempat, dan rute |

Data aktivitas disimpan di perangkat. Beberapa fitur menghubungi layanan pihak ketiga:

| Layanan | Yang dikirim atau diambil |
|---|---|
| [OpenFreeMap](https://openfreemap.org) | Potongan peta untuk area yang dilihat |
| [Photon](https://photon.komoot.io) | Kata pencarian dan posisi sekitar |
| [Valhalla (OpenStreetMap.de)](https://valhalla1.openstreetmap.de) | Titik awal dan tujuan rute |

## Kredit

Data peta © kontributor [OpenStreetMap](https://www.openstreetmap.org/copyright). Font [Fredoka](https://fonts.google.com/specimen/Fredoka) berlisensi OFL.
