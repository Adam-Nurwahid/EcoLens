# Mengaktifkan Login

Semua langkah di [Firebase Console](https://console.firebase.google.com/), project EcoLens.

## 1. Aktifkan metode login
Authentication → Sign-in method → aktifkan **Email/Password** dan **Google**.

## 2. Daftarkan SHA-1 (wajib untuk Google)
1. Di folder project jalankan `./gradlew signingReport`, lalu salin SHA-1 dan SHA-256 varian `debug`.
2. Project settings → Your apps → EcoLens → **Add fingerprint**.
3. Ulangi untuk keystore rilis. Jika terbit di Google Play, tambahkan juga SHA dari
   Play Console → App integrity → App signing key certificate.

## 3. Ganti google-services.json
Unduh ulang dari Project settings, lalu timpa `app/google-services.json`.

## 4. Aturan keamanan Firestore
`firestore.rules` di folder utama berisi usulan aturan: setiap orang hanya bisa mengubah datanya
sendiri. Aplikasi versi lama (login dengan nama) **berhenti bekerja** setelah aturan ini aktif,
jadi terapkan setelah pengguna memperbarui aplikasi. Setelah itu matikan juga metode login
**Anonymous**.

## Akun lama
Progres akun lama dipindahkan otomatis saat pengguna login pertama kali di HP yang **masih masuk**
dengan akun lamanya. Pengguna yang sudah keluar dari akun lama mulai dari nol, karena nama saja
tidak membuktikan siapa pemiliknya. Data lama tidak dihapus dari Firestore.
