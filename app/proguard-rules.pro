# ==========================================
# ProGuard Rules untuk EcoLens (LiteRT, Room, Firebase)
# ==========================================

# 1. LiteRT / TensorFlow Lite
-keep class com.google.ai.edge.litert.** { *; }
# LiteRT 1.x masih memakai package org.tensorflow.lite (dipanggil dari kode native)
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    @com.google.ai.edge.litert.** *;
}
-dontwarn com.google.ai.edge.litert.**

# 2. Room Database
-keep class androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

# 3. Firebase
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn com.google.firebase.**

# 4. Model data Firestore
# toObject() membaca field lewat reflection. Tanpa aturan ini R8 mengganti namanya,
# sehingga profil, skor, dan soal kuis kosong HANYA di build release.
-keep class com.kilas.ecolens.data.model.** { *; }

# 5. Login Google (Credential Manager memuat kelas ini lewat reflection)
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
