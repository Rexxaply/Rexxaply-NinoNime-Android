import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Aplikasi desktop NinoNime (Windows) — Compose Multiplatform Desktop, JVM 17.
// Fase 1: hanya UI dengan data mock (lihat data/MockRepository.kt). Tidak memakai kode modul :app.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    alias(libs.plugins.kotlin.compose)
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
}

compose.desktop {
    application {
        mainClass = "com.ninonime.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "NinoNime"
            packageVersion = "1.4.0"
            description = "NinoNime untuk Windows"
            vendor = "NinoNime"
            windows {
                shortcut = true
                menuGroup = "NinoNime"
                // JANGAN diganti: UUID tetap supaya installer baru menimpa versi lama, bukan terpasang ganda.
                upgradeUuid = "6e5fa97a-7947-4df9-9335-8241920edbc8"
                dirChooser = true
            }
        }
    }
}
