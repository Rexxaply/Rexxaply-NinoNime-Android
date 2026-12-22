# Pengganti Android untuk PC

Logika di `app/src/main/java/.../data` dipakai langsung oleh aplikasi PC (daftarnya di `desktop/bersama.txt`), tidak disalin.
Folder ini hanya berisi pengganti kecil untuk kelas Android yang disebut berkas-berkas itu, dengan nama yang sama.

- `android/`, `androidx/`, `com/google/`: penyimpanan, Base64, log, dan sejenisnya.
- `com/ninonime/app/`: bagian aplikasi HP yang tidak ada di PC (foto, folder 18+, layar komik).

Jangan menaruh tampilan atau logika baru di sini.
