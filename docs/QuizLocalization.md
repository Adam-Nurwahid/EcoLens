# Menerjemahkan Soal Kuis

Soal kuis disimpan di Firestore, bukan di dalam aplikasi. Field tanpa akhiran adalah versi
bahasa Indonesia. Untuk bahasa lain, tambahkan field baru dengan akhiran kode bahasa.
Field lama tidak perlu diubah.

| Dokumen | Field Indonesia | Contoh field Inggris |
|---|---|---|
| `quiz_levels/{levelId}` | `title`, `subtitle` | `title_en`, `subtitle_en` |
| `quiz_levels/{levelId}/questions/{id}` | `questionText`, `options`, `explanation` | `questionText_en`, `options_en`, `explanation_en` |

- Akhiran lain: `_es` (Spanyol), `_ar` (Arab).
- Urutan pencarian: bahasa pengguna → Inggris → Indonesia. Jadi terjemahkan ke **Inggris** dulu;
  itu langsung berlaku untuk semua pengguna di luar Indonesia.
- `options_en` harus berupa array dengan **jumlah dan urutan yang sama** dengan `options`, karena
  `correctAnswerIndex` dipakai bersama. Kalau jumlahnya berbeda, terjemahannya diabaikan.

## Mengisi terjemahan sekaligus

Skrip di `tools/quiz-i18n` mengambil semua soal ke `quiz.json` dan mengunggah terjemahannya.
Yang ditulis hanya field berakhiran bahasa; soal Indonesia dan kunci jawaban tidak diubah.

1. Firebase Console → Project settings → Service accounts → **Generate new private key**.
   Simpan **di luar** folder project. File ini memberi akses penuh ke database: jangan di-commit atau dibagikan.
2. Di `tools/quiz-i18n`, jalankan:
   ```bash
   npm install
   export GOOGLE_APPLICATION_CREDENTIALS="$HOME/path/ke/key.json"
   npm run export
   ```
3. Isi bagian `en`, `es`, dan `ar` di `quiz.json`. Yang dibiarkan kosong akan dilewati.
4. `npm run import`
