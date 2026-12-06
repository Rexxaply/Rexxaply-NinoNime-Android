// Modul uji JVM mandiri (tanpa Android SDK): mengompilasi berkas Kotlin MURNI dari app/ dan mengujinya dengan JUnit.
// Jalankan:  cd jvm-tests && gradle test      (CI: lihat langkah "Uji JVM" di .github/workflows/apk.yml)
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenCentral() } }
rootProject.name = "ninonime-jvm-tests"
