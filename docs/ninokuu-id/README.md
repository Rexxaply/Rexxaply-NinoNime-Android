# Tautan chapter di ninokuu.id

Situsnya ada di repo `Rexxaply/ninokuu-site` (GitHub Pages, tanpa rewrite). Terpasang di sana sebagai:

1. `c/index.html`, salinan `c/index.html` di folder ini.
2. Pengalih di `js/pages/profile-link.js` (skrip `404.html`), menggantikan baris `if (!m) {`:

```js
const chapter = location.pathname.match(/^\/c\/([A-Za-z0-9_-]+)\/?$/);      // tautan chapter komik: dilayani c/index.html
if (chapter) location.replace("/c/#" + chapter[1]);
else if (!m) {
```

Alamat `/c/<token>` tidak punya berkas, jadi GitHub Pages menampilkan `404.html`, yang mengalihkannya ke `/c/#<token>`. Token terenkripsi dan hanya dibuka
di aplikasi (`data/komik/ComicLink.kt`); halaman ini meneruskannya apa adanya. Di hosting yang bisa rewrite, cukup arahkan `/c/*` ke `/c/index.html`.

## assetlinks.json

**`/.well-known/assetlinks.json` di ninokuu.id sudah benar dan tidak perlu diubah**: memuat `com.ninonime.app` dan `com.ninonime.dev` dengan sidik jari keystore
yang dipakai CI. App Link diperiksa per domain, jadi `/c/` ikut sah. `assetlinks.template.json` hanya contoh untuk domain baru; jangan menimpa berkas yang sudah terpasang dengan contoh ini, karena tautan profil akan berhenti membuka aplikasi.

Sidik jari: `keytool -list -v -keystore <berkas> -alias <alias>`, baris `SHA256:`.

## Mengetes di HP

```
adb shell am start -a android.intent.action.VIEW -d "ninonime://c/4xxxjUUXzzvAUYZ2llRdBaa1hZwvtH4y4nNkfVw9dVde"
adb shell pm get-app-links com.ninonime.dev        # ninokuu.id harus "verified"
```
