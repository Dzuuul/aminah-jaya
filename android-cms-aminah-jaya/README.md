# Aminah CMS (Android)

Aplikasi Android native (Kotlin + Jetpack Compose) untuk admin toko. Memakai API yang sama dengan CMS web
(`https://api.aminahjaya.com/api`, lihat `data/Api.kt`), jadi datanya juga sama.

Fitur: ringkasan dashboard; pesanan + ubah status; produk (tambah/edit/hapus, foto dari galeri atau kamera
yang dikompres sebelum diunggah, kategori, varian warna/ukuran/rasa, BPOM) dan ubah cepat harga/stok;
kategori; pelanggan (hubungi lewat WhatsApp/telepon); notifikasi; kupon; flash sale; banner; blog;
dokumen legal; pengaturan toko; ganti password. Konten kaya produk (bahan, cara pakai, cerita, manfaat)
tetap diatur dari CMS web — aplikasi tidak mengirim field itu, jadi nilainya tidak berubah.

Batasan dari API: flash sale dan artikel blog tidak bisa diedit setelah dibuat (hapus lalu buat ulang),
dan jadwal banner / batas kupon yang sudah terisi bisa diubah tetapi tidak bisa dikosongkan.

## Build

```bash
export JAVA_HOME=~/.local/toolchains/jdk-17 ANDROID_HOME=~/Android/Sdk
./gradlew :app:testDebugUnitTest      # unit test parsing & format
# Uji kontrak terhadap api-cms LOKAL dengan database sementara (jangan production: tes ini menulis data):
CMS_API_TEST_BASE=http://127.0.0.1:8091/api CMS_API_TEST_EMAIL=... CMS_API_TEST_PASSWORD=... \
  ./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease        # APK: app/build/outputs/apk/release/app-release.apk
```

Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts` sebelum membagikan APK baru.

## Keystore

APK release ditandatangani dengan `keystore/release.jks`; password-nya ada di `keystore.properties`.
Keduanya tidak masuk git. **Cadangkan keduanya di tempat aman**: tanpa keystore yang sama, update APK
tidak bisa dipasang di atas versi lama (harus uninstall dulu).

## Pasang di HP

Kirim APK ke HP lalu buka, atau lewat kabel: `adb install -r app-release.apk`. Android akan meminta izin
"Instal aplikasi tidak dikenal" untuk aplikasi yang dipakai membuka APK.
