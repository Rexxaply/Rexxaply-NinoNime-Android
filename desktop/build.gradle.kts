import java.time.Duration
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// NinoNime untuk Windows: Kotlin + Compose Desktop. Logika sumber, akun, dan riwayat diambil langsung dari :app (lihat bersama.txt).
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(17) }

val pcVersion = providers.gradleProperty("pcVersion").getOrElse("2.1.0")
// folder unduhan rilis untuk pembaruan otomatis; kosong (build lokal) = tidak memeriksa pembaruan
val updateBase = providers.gradleProperty("updateBase").getOrElse("")
val appRoot = rootProject.file("app/src/main/java/com/ninonime/app")
val shared = file("bersama.txt").readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toSet()

// Alamat server dan kunci publik dibaca dari app/build.gradle.kts supaya hanya ditulis di satu tempat.
val buildConfig by tasks.registering {
    val src = rootProject.file("app/build.gradle.kts")
    val out = layout.buildDirectory.dir("generated/buildconfig")
    inputs.file(src); inputs.property("v", pcVersion); inputs.property("u", updateBase); outputs.dir(out)
    doLast {
        val text = src.readText()
        fun field(name: String) = Regex("""buildConfigField\("String", "$name", "\\"(.*?)\\""\)""").find(text)?.groupValues?.get(1) ?: error("$name tidak ditemukan di app/build.gradle.kts")
        val strings = listOf("SUPABASE_URL", "SUPABASE_ANON_KEY", "FALLBACK_URL", "FALLBACK_KEY", "SITE_URL").associateWith { field(it) } +
            mapOf("VERSION_NAME" to pcVersion, "UPDATE_BASE" to updateBase, "GOOGLE_WEB_CLIENT_ID" to "", "AUTH_SCHEME" to "ninonime-pc", "AUTH_REDIRECT" to "ninonime-pc://auth-callback")
        out.get().file("com/ninonime/app/BuildConfig.kt").asFile.apply { parentFile.mkdirs() }.writeText(buildString {
            appendLine("package com.ninonime.app\n\nobject BuildConfig {")
            appendLine("    const val DEV = false\n    const val DEMO_DATA = false")
            strings.forEach { (k, v) -> appendLine("    const val $k = \"$v\"") }
            appendLine("}")
        })
    }
}

// Gambar rank milik HP (bingkai label, emblem, dan efeknya) dipakai apa adanya; R dibuat dari nama berkasnya.
val rankArt = rootProject.file("app/src/main/res/drawable")
fun isRankArt(name: String) = Regex("(bg|fx|ic)_rank_\\w+\\.xml").matches(name)
val rankIds by tasks.registering {
    val out = layout.buildDirectory.dir("generated/rank")
    val names = rankArt.list().orEmpty().filter(::isRankArt).map { it.removeSuffix(".xml") }.sorted()
    inputs.property("n", names); outputs.dir(out)
    doLast {
        out.get().file("com/ninonime/app/R.kt").asFile.apply { parentFile.mkdirs() }.writeText(buildString {
            appendLine("package com.ninonime.app\n\nobject R {\n    object drawable {")
            names.forEachIndexed { i, n -> appendLine("        const val $n = ${i + 1}") }
            appendLine("    }\n    val names = listOf(\"\", ${names.joinToString { "\"$it\"" }})\n}")
        })
    }
}

sourceSets.main {
    kotlin {
        srcDir("src/android-pc/kotlin")
        srcDir(buildConfig)
        srcDir(rankIds)
        srcDir(rootProject.file("app/src/main/java"))
        // dari :app hanya berkas yang terdaftar di bersama.txt
        exclude { e -> !e.isDirectory && e.file.startsWith(appRoot.parentFile) && e.file.relativeTo(appRoot).invariantSeparatorsPath !in shared }
    }
}

// Huruf gaya nama, maskot, dan suara ikut .jar kodenya, bukan .jar aset: ukurannya kecil dan pembaruannya tetap ringan.
tasks.processResources {
    from(rootProject.file("app/src/main/res/font")) { into("font"); exclude("poppins_bold.ttf") }
    from(rootProject.file("app/src/main/res/drawable-nodpi")) { into("maskot"); include("maskot_*.webp") }
    from(rootProject.file("app/src/main/res/raw")) { into("nada"); include("nada_*.wav") }
}

// Kode aplikasi dan aset besarnya dipisah jadi dua .jar. Berkas aset yang isinya sama harus sama persis di setiap build, karena pembaruan kecil
// hanya membawa .jar kodenya (lihat dasar.ps1). Tanpa kompresi supaya pemasangnya bisa memampatkannya lebih baik.
tasks.jar { archiveBaseName = "ninonime-pc"; entryCompression = ZipEntryCompression.STORED }
val assets by tasks.registering(Jar::class) {
    archiveBaseName = "aset"; isPreserveFileTimestamps = false; isReproducibleFileOrder = true
    from(rootProject.file("pc/cast/tampilan/huruf")) { into("font") }
    from(rootProject.file("app/src/main/res/drawable/logo.png"))
    from(rootProject.file("app/src/main/res/drawable-nodpi")) { include("nk_logo.png", "nk_wordmark.png") }
    from(rootProject.file("pc/ikon.ico"))
    from(rankArt) { into("rank"); include { isRankArt(it.name) } }
    // bingkai avatar klasik: WebP bergerak yang sama dengan di HP
    from(rootProject.file("app/src/main/res/raw")) { into("bingkai"); include("sov_av_*.webp") }
    // bubble chat bertema rank: bingkai (cf), ornamen (co), dan partikel (cx)
    from(rootProject.file("app/src/main/res/raw")) { into("bubble"); include("sov_cf_*.webp", "sov_co_*.webp", "sov_cx_*.webp") }
}

dependencies {
    runtimeOnly(files(assets))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.jsoup)
    implementation(libs.kotlinx.serialization.json)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.coroutines.get()}")
    // yang di Android sudah bawaan sistem
    implementation("org.json:json:20240303")
    // warna bilah judul Windows dan penguncian sesi login ke akun Windows
    implementation("net.java.dev.jna:jna-platform:5.14.0")
    // gambar QR "masuk lewat HP"
    implementation("com.google.zxing:core:3.5.3")
    // ekstraksi arsip Batch Offline (RAR4/RAR5 via junrar, 7Z via commons-compress + xz)
    implementation(libs.junrar)
    implementation(libs.commons.compress)
    implementation(libs.commons.io)
    implementation(libs.commons.lang3)
    implementation(libs.xz)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.slf4j.nop)
    testImplementation(kotlin("test-junit"))
}

tasks.test {
    timeout = Duration.ofMinutes(15)          // harus di bawah batas langkahnya di desktop.yml
    useJUnit()
    testLogging { showStandardStreams = true; events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    systemProperty("java.awt.headless", if (project.hasProperty("layar")) "false" else "true")      // -Playar: jendela sungguhan (WindowTest)
    systemProperty("ninonime.layar", layout.buildDirectory.dir("layar").get().asFile.path)
}

compose.desktop {
    application {
        mainClass = "com.ninonime.desktop.MainKt"
        // tiap 20 detik diam, Java membersihkan diri sedikit-sedikit di latar dan mengembalikan memori yang kosong ke Windows
        jvmArgs("-Xms48m", "-Xmx512m", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30", "-XX:G1PeriodicGCInterval=20000", "-XX:MaxGCPauseMillis=20", "-XX:+UseStringDeduplication", "-Dfile.encoding=UTF-8")
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            modules("java.naming", "java.logging", "java.management", "jdk.httpserver", "jdk.crypto.ec", "jdk.unsupported")
            packageName = "NinoNime"
            packageVersion = pcVersion
            description = "NinoNime untuk Windows"
            // mpv ikut dipasang: bawaan/windows-x64/mpv/NinoNimeVideo.exe, diisi oleh .github/workflows/desktop.yml
            appResourcesRootDir.set(project.layout.projectDirectory.dir("bawaan"))
            vendor = "NinoNime"
            windows {
                shortcut = true
                menuGroup = "NinoNime"
                iconFile.set(rootProject.file("pc/ikon.ico"))
                // JANGAN diganti: UUID tetap supaya installer baru menimpa versi lama, bukan terpasang ganda.
                upgradeUuid = "6e5fa97a-7947-4df9-9335-8241920edbc8"
                dirChooser = true
                perUserInstall = true
            }
        }
    }
}
