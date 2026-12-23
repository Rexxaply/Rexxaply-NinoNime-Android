# Dipanggil CI (Windows): memasang NinoNime, menukar isinya dengan versi lama, lalu menekan "Perbarui" di pop-up dan memastikan versinya berganti.
param([string]$Version)
$ErrorActionPreference = "Stop"
$dir = "$env:LOCALAPPDATA\Programs\NinoNime"; $exe = "$dir\NinoNime.exe"
$old = (Resolve-Path "desktop\build\compose\binaries\main\app\NinoNime").Path
function Running { @(Get-Process NinoNime -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $exe }) }
# kosong selama berkasnya sedang diganti pemasang
function Installed { [regex]::Match("$(Get-Content "$dir\app\NinoNime.cfg" -Raw -ErrorAction SilentlyContinue)", "app-version=([\d.]+)").Groups[1].Value }

Start-Process dist\NinoNime-Setup.exe -ArgumentList "/VERYSILENT", "/SUPPRESSMSGBOXES", "/TASKS=" -Wait
if (Running) { throw "pemasangan senyap biasa tidak boleh membuka aplikasinya" }
$null = ./desktop/dasar.ps1 -App $old -List "$env:RUNNER_TEMP\lama.txt"
"berbeda antara versi lama dan baru:"; Compare-Object (Get-Content "$env:RUNNER_TEMP\lama.txt") (Get-Content dist\isi.txt) | ForEach-Object { "  $($_.SideIndicator) $($_.InputObject)" }
robocopy "$old\app" "$dir\app" /MIR /NFL /NDL /NJH /NJS /NP | Out-Null
if ((Installed) -ne "2.1.1") { throw "versi lama tidak siap: $(Installed)" }
$srv = Start-Process python -ArgumentList "-m", "http.server", "8123", "--bind", "127.0.0.1", "--directory", "$PWD\dist" -PassThru -WindowStyle Hidden -RedirectStandardError "$env:RUNNER_TEMP\server.log"

Add-Type -AssemblyName System.Drawing, System.Windows.Forms
Add-Type -Namespace M -Name U -MemberDefinition '[DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y); [DllImport("user32.dll")] public static extern void mouse_event(uint f, uint x, uint y, uint d, IntPtr e); [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();'
$null = [M.U]::SetProcessDPIAware()
function Shot($name) {
  $b = [Windows.Forms.Screen]::PrimaryScreen.Bounds
  $img = New-Object Drawing.Bitmap $b.Width, $b.Height
  [Drawing.Graphics]::FromImage($img).CopyFromScreen(0, 0, 0, 0, $img.Size)
  if ($name) {
    $ms = New-Object IO.MemoryStream; $img.Save($ms, [Drawing.Imaging.ImageFormat]::Jpeg); $t = [Convert]::ToBase64String($ms.ToArray())
    for ($i = 0; $i -lt $t.Length; $i += 4000) { Write-Host ("LAYAR|$name|" + $t.Substring($i, [Math]::Min(4000, $t.Length - $i))) }
  }
  $img
}
# tombol merah menyala hanya ada di pop-up: tombol lain di belakangnya digelapkan
function RedButton {
  $img = Shot $null; $xs = @(); $ys = @()
  for ($y = 0; $y -lt $img.Height; $y += 4) { for ($x = 0; $x -lt $img.Width; $x += 4) { $c = $img.GetPixel($x, $y); if ([Math]::Abs($c.R - 0xE0) -le 6 -and [Math]::Abs($c.G - 0x24) -le 8 -and [Math]::Abs($c.B - 0x2A) -le 8) { $xs += $x; $ys += $y } } }
  if ($xs.Count -lt 60) { return $null }
  # tombol "Masuk" di halaman masuk sama merahnya tetapi jauh lebih lebar: pop-upnya belum muncul
  $mid = [int](($ys | Measure-Object -Average).Average / 4) * 4
  $row = @(for ($i = 0; $i -lt $xs.Count; $i++) { if ($ys[$i] -eq $mid) { $xs[$i] } }) | Measure-Object -Minimum -Maximum
  if ($row.Maximum - $row.Minimum -gt 300) { return $null }
  , @([int](($xs | Measure-Object -Average).Average), [int](($ys | Measure-Object -Average).Average))
}

Start-Process $exe
$at = $null
foreach ($n in 1..40) { Start-Sleep 2; if ($n -ge 6) { $at = RedButton; if ($at) { break } } }
$null = Shot "pembaruan-1"
if (-not $at) { throw "pop-up pembaruan tidak muncul" }
Start-Sleep 2; $now = RedButton; if ($now) { $at = $now }
"tombol Perbarui di $($at -join ', ')"
$null = [M.U]::SetCursorPos($at[0], $at[1]); Start-Sleep 1
[M.U]::mouse_event(2, 0, 0, 0, [IntPtr]::Zero); Start-Sleep -Milliseconds 80; [M.U]::mouse_event(4, 0, 0, 0, [IntPtr]::Zero)
Start-Sleep 1; $null = Shot "pembaruan-2"
$ok = $false
foreach ($n in 1..60) { Start-Sleep 2; if ((Installed) -eq $Version -and (Running)) { $ok = $true; break } }
Start-Sleep 5; $null = Shot "pembaruan-3"
if (-not $ok) { Get-Content "$env:LOCALAPPDATA\NinoNime Cache\pembaruan.log" -Tail 60 -ErrorAction SilentlyContinue; throw "tidak diperbarui: versi $(Installed), berjalan $((Running).Count)" }
Start-Sleep 10
if (-not (Running)) { throw "aplikasi tertutup lagi setelah diperbarui" }
$un = "HKCU:", "HKLM:" | ForEach-Object { "$_\Software\Microsoft\Windows\CurrentVersion\Uninstall\*" }
$list = @(Get-ItemProperty $un -ErrorAction SilentlyContinue | Where-Object { $_.DisplayName -like "NinoNime*" })
if ($list.Count -ne 1) { throw "NinoNime terpasang ganda" }
# yang diunduh hanya pemasang kecil, dan hasilnya sama persis dengan memasang penuh
$asked = @(Get-Content "$env:RUNNER_TEMP\server.log" | Select-String "GET /(\S+)" | ForEach-Object { $_.Matches[0].Groups[1].Value } | Select-Object -Unique)
if ($asked -notcontains "NinoNime-Update.exe" -or $asked -contains "NinoNime-Setup.exe") { throw "bukan pembaruan kecil: $asked" }
foreach ($line in Get-Content dist\isi.txt) {
  $f = Join-Path $dir $line.Substring(65)
  if (-not (Test-Path -LiteralPath $f) -or (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash -ne $line.Substring(0, 64)) { throw "berkas tidak sama setelah pembaruan kecil: $f" }
}
if (@(Get-ChildItem "$dir\app\ninonime-pc*.jar", "$dir\app\skiko-awt-runtime-*.jar").Count -ne 2) { throw "berkas .jar versi lama tertinggal" }
"diperbarui dari 2.1.1 ke $(Installed), terbuka lagi sendiri"
Stop-Process $srv -Force
exit 0      # robocopy memakai kode 1 untuk "ada berkas yang disalin"
