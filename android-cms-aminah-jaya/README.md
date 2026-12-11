# Aminah CMS (Android)

Aplikasi Android native (Kotlin + Jetpack Compose) untuk admin toko. Memakai API yang sama dengan CMS web
(`https://api.aminahjaya.com/api`, lihat `data/Api.kt`), jadi datanya juga sama.

Fitur versi ini: login admin, ringkasan dashboard, daftar & detail pesanan + ubah status, daftar produk +
ubah harga/stok. Fitur lain (buat produk, blog, banner, kupon, dokumen legal, pengaturan) tetap di CMS web.

## Build

```bash
export JAVA_HOME=~/.local/toolchains/jdk-17 ANDROID_HOME=~/Android/Sdk
./gradlew :app:testDebugUnitTest      # unit test parsing & format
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
