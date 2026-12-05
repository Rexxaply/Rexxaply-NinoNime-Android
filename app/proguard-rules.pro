# Aturan R8/ProGuard NinoNime (DISIAPKAN, BELUM DIPAKAI: isMinifyEnabled masih false dan build.gradle.kts belum mengacu ke berkas ini).
# Cara mengaktifkan nanti (di app/build.gradle.kts, hanya atas izin Reza):
#   debug/release { isMinifyEnabled = true; isShrinkResources = true
#                   proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
# LALU uji APK hasilnya di perangkat: masuk, putar HLS/embed, unduh, klip, stiker (ML Kit), push, update.
#
# Fakta kode saat berkas ini ditulis (commit dev):
#  • Tidak ada kelas @Serializable, Gson/Moshi, Parcelize, ServiceLoader, atau Class.forName di app/src/main → JSON dibaca
#    manual lewat org.json / JsonObject; refleksi aplikasi sendiri tidak ditemukan.
#  • Tidak memakai SDK Supabase: Supa.kt memanggil REST lewat OkHttp, jadi tidak ada aturan khusus Supabase.
#  • Pustaka (OkHttp, Media3, Firebase, ML Kit, Coil, Compose) membawa consumer rules sendiri.

# ---- kotlinx-serialization (dipasang bila nanti ada kelas @Serializable; aman bila tidak ada) ----
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-if @kotlinx.serialization.Serializable class ** { static **$* *; }
-keepclassmembers class <2>$<3> { kotlinx.serialization.KSerializer serializer(...); }
-if @kotlinx.serialization.Serializable class ** { public static ** INSTANCE; }
-keepclassmembers class <1> { public static <1> INSTANCE; kotlinx.serialization.KSerializer serializer(...); }

# ---- OkHttp 4.12 + okhttp-dnsoverhttps: penyedia TLS opsional tidak ada di Android ----
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---- Jsoup 1.18: anotasi/pustaka opsional ----
-dontwarn org.jspecify.annotations.**
-dontwarn com.google.re2j.**
-dontwarn javax.annotation.**

# ---- Media3 (ExoPlayer/HLS/UI/Transformer): consumer rules sudah ada; hanya diam-kan peringatan opsional ----
-dontwarn androidx.media3.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**

# ---- Firebase Messaging + ML Kit: consumer rules bawaan; pertahankan layanan push yang dibuat lewat manifest ----
-keep class com.ninonime.app.data.PushService { *; }

# ---- Ketahanan stack trace (untuk membaca laporan galat) ----
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
