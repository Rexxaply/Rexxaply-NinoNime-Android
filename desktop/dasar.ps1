# Dipakai CI (Windows): menandai hasil createDistributable dengan sidik jari "dasar"-nya, yaitu semua berkas selain yang selalu berganti tiap versi.
# Pemasangan yang dasarnya sama cukup memakai pemasang kecil (NinoNime-Update.exe); yang berbeda memakai pemasang penuh.
#   -Small <folder> = menyalin berkas yang selalu berganti ke sana, untuk isi pemasang kecil
#   -List <berkas>  = menulis daftar "SHA-256 path" seluruh berkasnya
param([Parameter(Mandatory)][string]$App, [string]$Small, [string]$List)
$ErrorActionPreference = "Stop"
# skiko-awt-runtime dikemas ulang oleh Compose di tiap build, jadi isi dan namanya selalu berbeda (pustaka .dll-nya terpisah dan tetap)
$always = '^(NinoNime\.exe|app/(NinoNime\.cfg|\.jpackage\.xml|ninonime-pc[^/]*\.jar|skiko-awt-runtime-[^/]*\.jar|dasar\.txt))$'
$root = (Resolve-Path $App).Path.TrimEnd('\')
Remove-Item "$root\app\dasar.txt" -ErrorAction SilentlyContinue
function Lines { Get-ChildItem $root -Recurse -File -Force | ForEach-Object { "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower()) $($_.FullName.Substring($root.Length + 1).Replace('\', '/'))" } }
function PathOf($line) { $line.Substring(65) }

$fixed = [string[]]@(Lines | Where-Object { (PathOf $_) -notmatch $always })
[Array]::Sort($fixed, [StringComparer]::Ordinal)
$bytes = [Text.Encoding]::UTF8.GetBytes(($fixed -join "`n"))
$base = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($bytes)).ToLower()
[IO.File]::WriteAllText("$root\app\dasar.txt", $base)

$all = @(Lines); $moving = @($all | Where-Object { (PathOf $_) -match $always } | ForEach-Object { PathOf $_ })
if (@($moving -like "app/ninonime-pc*.jar").Count -ne 1) { throw "berkas kode aplikasinya tidak dikenali: $moving" }
if ($List) { $all | Set-Content $List -Encoding utf8NoBOM }
if ($Small) { foreach ($p in $moving) { $to = Join-Path $Small $p; New-Item -ItemType Directory -Force (Split-Path $to) | Out-Null; Copy-Item -LiteralPath (Join-Path $root $p) $to -Force } }
$base
