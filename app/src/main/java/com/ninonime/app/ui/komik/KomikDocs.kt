package com.ninonime.app.ui.komik

/** Teks Kebijakan privasi & Ketentuan pengguna Ninokuu (disalin dari docs.js ninokuu-manga). */
internal object KomikDocs {
    class Doc(val title: String, val updated: String, val intro: String, val secs: List<Pair<String, String>>)
    val privacy = Doc("Kebijakan privasi", "14 November 2026", "Kebijakan ini menjelaskan data apa yang dikumpulkan Ninokuu, untuk apa dipakai, dan bagaimana kamu bisa mengaturnya. Kami hanya mengumpulkan data yang dibutuhkan agar aplikasi berjalan.", listOf(
        "Data yang kami simpan" to "Saat kamu membuat akun:\n• Alamat email dan password (password disimpan dalam bentuk terenkripsi, bukan teks asli)\n• Koleksi/bookmark, riwayat dan posisi baca\n• Pengaturan aplikasi seperti mode baca dan format unduhan\n• Token notifikasi perangkat, agar kamu bisa menerima kabar chapter baru",
        "Data yang tetap di HP" to "File unduhan, cache gambar, dan file backup offline hanya disimpan di penyimpanan HP-mu. File ini tidak dikirim ke server kami.",
        "Untuk apa data dipakai" to "• Menyinkronkan koleksi dan riwayat baca di semua perangkatmu\n• Mengirim notifikasi chapter baru dari komik yang kamu ikuti\n• Memperbaiki bug dari laporan yang kamu kirim sendiri",
        "Yang tidak kami lakukan" to "• Tidak menjual atau menyewakan data pribadimu\n• Tidak menampilkan iklan yang memakai data pribadimu\n• Tidak membaca file lain di HP selain folder Ninokuu",
        "Layanan pihak ketiga" to "Ninokuu memakai Supabase untuk akun dan sinkronisasi, serta Firebase Cloud Messaging untuk notifikasi. Saat membuka komik, aplikasi terhubung ke situs sumber (Komiku, Kiryuu, Shinigami, WestManga) yang punya kebijakan privasinya sendiri.",
        "Hak kamu" to "Kamu bisa mengubah email dan password, mematikan notifikasi, keluar dari semua perangkat, atau meminta akunmu beserta seluruh datanya dihapus lewat server Discord Ninokuu.",
        "Perubahan kebijakan" to "Jika kebijakan ini berubah, kami akan memberi tahu lewat aplikasi sebelum perubahan berlaku.",
    ))
    val terms = Doc("Ketentuan pengguna", "15 November 2026", "Dengan mengunduh, memasang, atau memakai Ninokuu, kamu menyetujui ketentuan di bawah ini. Versi lengkapnya juga ada di ninokuu.site/syarat.", listOf(
        "Penyebaran aplikasi" to "Aplikasi Ninokuu tidak boleh disebarluaskan di luar sepengetahuan developer.\n• Jangan membagikan atau mengunggah ulang file APK ke grup, media sosial, situs, penyimpanan cloud, atau toko aplikasi\n• Jangan membuat salinan (mirror) atau tautan unduhan selain milik developer\n• Jangan menjual atau meminta bayaran untuk aplikasi maupun aksesnyaSatu-satunya tempat resmi mengunduh Ninokuu adalah ninokuu.site.",
        "Keaslian aplikasi" to "Dilarang mengubah, membongkar (decompile), mengemas ulang, atau menghapus identitas Ninokuu. Versi yang tidak berasal dari ninokuu.site tidak didukung dan bisa diblokir dari layanan.",
        "Tentang layanan" to "Ninokuu adalah aplikasi pembaca gratis yang menampilkan konten dari situs sumber pihak ketiga. Kami tidak membuat, memiliki, atau mengunggah komik yang ditampilkan.",
        "Hak cipta" to "Hak cipta setiap karya dimiliki penulis, ilustrator, dan penerbitnya. Pemilik hak yang keberatan karyanya dapat ditampilkan bisa menghubungi kami, dan sumber terkait akan kami tinjau dan nonaktifkan bila perlu.",
        "Akun kamu" to "• Kamu bertanggung jawab menjaga kerahasiaan password\n• Satu akun untuk satu orang; jangan dipinjamkan atau diperjualbelikan\n• Nama, foto, dan pesan di chat atau komentar harus sopan dan tidak melanggar hukum",
        "Penggunaan yang dilarang" to "• Menyebarkan ulang atau menjual file unduhan dari aplikasi\n• Mengganggu, membebani, atau mencoba membobol server Ninokuu\n• Spam, ujaran kebencian, pelecehan, atau konten ilegal di chat dan komentar\n• Memakai aplikasi untuk hal yang melanggar hukum",
        "Unduhan" to "File unduhan untuk dibaca pribadi secara offline. Kamu bertanggung jawab atas penyimpanan HP-mu sendiri, termasuk file yang terhapus lewat fitur hapus otomatis.",
        "Ketersediaan" to "Situs sumber bisa berubah, lambat, atau tidak tersedia sewaktu-waktu di luar kendali kami. Layanan diberikan sebagaimana adanya tanpa jaminan selalu aktif.",
        "Pelanggaran" to "Kami dapat memberi peringatan, membisukan, menangguhkan, atau menghapus akun, serta mencabut akses ke aplikasi bagi yang melanggar ketentuan ini.",
        "Dukungan sukarela" to "Dukungan lewat Trakteer bersifat sukarela, tidak membuka konten berbayar, dan tidak dapat dikembalikan.",
        "Perubahan ketentuan" to "Ketentuan ini dapat diperbarui. Jika kamu tetap memakai Ninokuu setelah pembaruan, berarti kamu menyetujui ketentuan terbaru.",
    ))
}
