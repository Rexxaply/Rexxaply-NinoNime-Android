#!/usr/bin/env bash
# Nomor build untuk semua workflow = nomor run Actions + variabel repo BUILD_OFFSET (kosong = 0).
# Nomor run mulai lagi dari 1 di repo baru, sedangkan versi yang turun ditolak HP dan PC yang sudah terpasang. Karena itu di repo lain BUILD_OFFSET
# wajib diisi: repo baru = nomor run terbesar di repo lama (Build APK, Build PC, Build Desktop); repo yang hanya berganti nama = 1.
# Dipanggil lewat `tr -d '\r' < .github/nomor-build.sh | bash` karena git di Windows bisa mengubah akhir barisnya.
set -euo pipefail
off="${BUILD_OFFSET:-0}"
if ! [[ "$off" =~ ^[0-9]{1,5}$ ]]; then
  echo "::error::Variabel repo BUILD_OFFSET harus angka bulat, isinya sekarang bukan angka yang sah." >&2; exit 1
fi
off=$((10#$off))
if [ "$GITHUB_REPOSITORY" != "Rexxaply/Rexxaply-NinoNime-Android" ] && [ "$off" -lt 1 ]; then
  echo "::error::Isi variabel repo BUILD_OFFSET dulu: nomor run terbesar di repo lama, atau 1 bila repo ini hanya berganti nama." >&2; exit 1
fi
echo $((GITHUB_RUN_NUMBER + off))
