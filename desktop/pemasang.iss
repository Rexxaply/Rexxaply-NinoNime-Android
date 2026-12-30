; Pemasang aplikasi NinoNime PC penuh (Inno Setup), dengan tampilan yang sama seperti pemasang penerima Cast (pc/pemasang/tampilan.iss).
; Dibangun oleh .github/workflows/desktop.yml:
;   iscc /DSmall /DBase=<sidik jari> … = NinoNime-Update.exe, pemasang kecil untuk pembaruan dari dalam aplikasi (berkasnya dipilih desktop/dasar.ps1)
;   iscc /DNinoVer=2.1.3 /DNeedMB=250 /DAppDir=<folder hasil createDistributable> /DOutDir=<folder tujuan> desktop\pemasang.iss
#ifndef NinoVer
  #define NinoVer "0.0.0"
#endif
#ifndef NeedMB
  #define NeedMB 300
#endif
#define AppLabel "NinoNime"
#define TagLine "Anime, donghua, drama, dan film di PC-mu"
#define DoneLine "Masuk dengan akunmu, atau pindai kode QR dari HP"
#define Tick1 "Buat pintasan di desktop"
#define Tick2nd ""

[Setup]
; JANGAN diganti: dipakai untuk mengenali pemasangan sebelumnya
AppId={{B7C4E0B1-9A7D-4C0B-8F0E-2D5A4E6F7A10}
AppName=NinoNime
AppVersion={#NinoVer}
AppPublisher=NinoNime
DefaultDirName={localappdata}\Programs\NinoNime
DisableProgramGroupPage=yes
DisableWelcomePage=no
DisableDirPage=no
DisableReadyPage=yes
DirExistsWarning=no
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
; gambar dan huruf tampilannya ada di pc/
SourceDir=..\pc
OutputDir={#OutDir}
#ifdef Small
OutputBaseFilename=NinoNime-Update
; ukuran di daftar aplikasi Windows tetap ukuran seluruh aplikasinya
UninstallDisplaySize={#emit Int(NeedMB) * 1048576}
#else
OutputBaseFilename=NinoNime-Setup
#endif
SetupIconFile=ikon.ico
UninstallDisplayIcon={app}\NinoNime.exe
WizardStyle=modern
WizardResizable=no
Compression=lzma2
SolidCompression=yes
CloseApplications=no

[Tasks]
Name: desktopicon; Description: "Buat pintasan di desktop"

[InstallDelete]
; nama berkas .jar berubah tiap versi: yang lama dibuang supaya tidak menumpuk
#ifdef Small
Type: files; Name: "{app}\app\ninonime-pc*.jar"
Type: files; Name: "{app}\app\skiko-awt-runtime-*.jar"
#else
Type: filesandordirs; Name: "{app}\app"; Check: HasOld
Type: filesandordirs; Name: "{app}\runtime"; Check: HasOld
#endif

[Files]
Source: "{#AppDir}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion
Source: "..\desktop\ninokuu.ico"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\NinoNime"; Filename: "{app}\NinoNime.exe"
; pintu langsung ke Ninokuu (baca komik) di dalam aplikasi yang sama
Name: "{autoprograms}\Ninokuu"; Filename: "{app}\NinoNime.exe"; Parameters: "--ninokuu"; IconFilename: "{app}\ninokuu.ico"
Name: "{autodesktop}\NinoNime"; Filename: "{app}\NinoNime.exe"; Check: WantIcon

[Run]
Filename: "{app}\NinoNime.exe"; Description: "Buka NinoNime"; Flags: nowait postinstall skipifsilent
Filename: "{app}\NinoNime.exe"; Flags: nowait; Check: IsUpdate

#ifndef Small
#include "..\pc\pemasang\tampilan.iss"
#endif

[Registry]
; dinyalakan dari dalam aplikasi (Hubungkan HP); di sini hanya dibersihkan saat dicopot
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: none; ValueName: "NinoNime"; Flags: uninsdeletevalue dontcreatekey

; tautan ninonime:// dari browser, misalnya tombol "Kembali ke NinoNime" sesudah verifikasi email. Isinya tidak dibaca aplikasi (platform/Startup.kt)
Root: HKCU; Subkey: "Software\Classes\ninonime"; ValueType: string; ValueData: "URL:NinoNime"; Flags: uninsdeletekey
Root: HKCU; Subkey: "Software\Classes\ninonime"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""
Root: HKCU; Subkey: "Software\Classes\ninonime\shell\open\command"; ValueType: string; ValueData: """{app}\NinoNime.exe"" --tautan ""%1"""

[UninstallDelete]
Type: filesandordirs; Name: "{userappdata}\NinoNime"
Type: filesandordirs; Name: "{localappdata}\NinoNime Cache"

[Code]
const UNINST = 'Software\Microsoft\Windows\CurrentVersion\Uninstall';

var MovedFrom: String;
    Finished: Boolean;
#ifdef Small
    Gui, WantStart: Boolean;      // tanpa tampilan khusus: selalu berjalan senyap

procedure StartUi; begin end;
procedure StopUi; begin end;
procedure UiPage(CurPageID: Integer); begin end;
#endif

function HasOld: Boolean;
begin
  Result := FileExists(ExpandConstant('{app}\NinoNime.exe'));
end;

function WantIcon: Boolean;
begin
  if Gui then Result := WantStart else Result := WizardIsTaskSelected('desktopicon');
end;

// Folder pemasangan sebelumnya, atau '' bila belum pernah dipasang.
function OldDir: String;
begin
  if not RegQueryStringValue(HKCU, UNINST + '\{B7C4E0B1-9A7D-4C0B-8F0E-2D5A4E6F7A10}_is1', 'Inno Setup: App Path', Result) then Result := '';
end;

// dijalankan oleh aplikasinya sendiri saat pembaruan otomatis (desktop/.../update/Installer.kt): senyap, lalu aplikasinya dibuka lagi
function IsUpdate: Boolean;
begin
  Result := ExpandConstant('{param:UPDATE|0}') = '1';
end;

#ifdef Small
// Isinya tidak lengkap, jadi hanya boleh menimpa pemasangan yang berkas lainnya sudah sama.
function InitializeSetup: Boolean;
var Mine: AnsiString;
begin
  Result := (OldDir <> '') and LoadStringFromFile(AddBackslash(OldDir) + 'app\dasar.txt', Mine) and (Trim(String(Mine)) = '{#Base}');
  if Result then Exit;
  Log('Dasar berbeda: ' + String(Mine));
  SuppressibleMsgBox('Berkas ini hanya untuk pembaruan dari dalam NinoNime. Untuk memasang, pakai NinoNime-Setup.exe.', mbInformation, MB_OK, IDOK);
end;
#endif

// Program yang sedang berjalan tidak bisa dibuka untuk ditulis.
function InUse(Path: String): Boolean;
var F: TFileStream;
begin
  Result := False;
  if not FileExists(Path) then Exit;
  try
    F := TFileStream.Create(Path, fmOpenReadWrite);
    F.Free;
  except
    Result := True;
  end;
end;

// Meminta [Name] tutup sampai [Tries] kali, lalu memastikannya dari berkasnya sendiri: jawaban taskkill tidak bisa dipegang, karena proses
// peluncurnya tidak punya jendela dan selalu dianggap gagal walau aplikasinya sedang menutup diri.
function Gone(Name, How, Sub: String; Tries: Integer): Boolean;
var R, I: Integer; Here, There: String;
begin
  Result := False;
  Here := ExpandConstant('{app}\') + Sub + Name;
  There := AddBackslash(OldDir) + Sub + Name;
  for I := 1 to Tries do begin
    if not Exec(ExpandConstant('{sys}\taskkill.exe'), How + '/im ' + Name, '', SW_HIDE, ewWaitUntilTerminated, R) then R := 128;
    if FileExists(Here) or FileExists(There) then Result := not InUse(Here) and not InUse(There) else Result := R = 128;
    if Result then Exit;
    Sleep(400);
  end;
  Log(Name + ' masih berjalan');
end;

// Berkas program baru boleh disentuh setelah aplikasinya benar-benar tertutup; kalau tidak, isinya terhapus separuh dan tidak bisa dibuka.
function StopApp: Boolean;
var R: Integer;
begin
  // versi yang bisa tinggal di dekat jam diminta keluar lewat pesannya sendiri, karena menutup jendelanya saja tidak mematikannya
  if FileExists(ExpandConstant('{userappdata}\NinoNime\jalan.txt')) and FileExists(AddBackslash(OldDir) + 'NinoNime.exe') then
    Exec(AddBackslash(OldDir) + 'NinoNime.exe', '--keluar', '', SW_HIDE, ewWaitUntilTerminated, R);
  // minta tutup baik-baik dulu supaya sesi, ukuran jendela, dan riwayatnya sempat tersimpan
  Result := Gone('NinoNime.exe', '', '', 30) or Gone('NinoNime.exe', '/f ', '', 15);
  // pemutar videonya biasanya sudah ditutup aplikasinya; kalau tertinggal, berkasnya terkunci dan tidak bisa diganti
  if Result then Result := Gone('NinoNimeVideo.exe', '/f ', 'app\resources\mpv\', 12);
end;

function MsiEnumRelatedProducts(Upgrade: String; Reserved, Index: LongWord; Product: String): Integer; external 'MsiEnumRelatedProductsW@msi.dll stdcall delayload';

// Versi awal memakai pemasang bawaan (MSI, upgradeUuid di desktop/build.gradle.kts). Dicopot supaya NinoNime tidak terpasang ganda;
// akun dan pengaturannya tidak ikut terhapus. Kodenya dikumpulkan dulu karena daftarnya berubah selama mencopot.
procedure RemoveMsi;
var Codes: array of String; Code: String; I, R: Integer;
begin
  SetLength(Code, 39);
  while (GetArrayLength(Codes) < 8) and (MsiEnumRelatedProducts('{6E5FA97A-7947-4DF9-9335-8241920EDBC8}', 0, GetArrayLength(Codes), Code) = 0) do begin
    I := GetArrayLength(Codes);
    SetArrayLength(Codes, I + 1);
    Codes[I] := Copy(Code, 1, 38);
  end;
  for I := 0 to GetArrayLength(Codes) - 1 do begin
    Exec(ExpandConstant('{sys}\msiexec.exe'), '/x ' + Codes[I] + ' /qn /norestart', '', SW_HIDE, ewWaitUntilTerminated, R);
    Log('Versi MSI dicopot: ' + IntToStr(R));
  end;
end;

procedure InitializeWizard;
begin
  StartUi;
  // memasang ulang: pintasan yang sudah dihapus pengguna tidak dibuat lagi tanpa diminta
  if Gui and (OldDir <> '') then WantStart := FileExists(ExpandConstant('{autodesktop}\NinoNime.lnk'));
end;

procedure DeinitializeSetup;
var R: Integer;
begin
  StopUi;
  // pembaruan otomatis yang batal tidak boleh meninggalkan pengguna tanpa aplikasi: yang lama dibuka lagi
  if IsUpdate and not Finished and (OldDir <> '') and FileExists(AddBackslash(OldDir) + 'NinoNime.exe') then
    Exec(AddBackslash(OldDir) + 'NinoNime.exe', '', '', SW_SHOWNORMAL, ewNoWait, R);
end;

procedure CurPageChanged(CurPageID: Integer);
begin
  UiPage(CurPageID);
end;

function ShouldSkipPage(PageID: Integer): Boolean;
begin
  Result := Gui and (PageID = wpSelectTasks);
end;

procedure CancelButtonClick(CurPageID: Integer; var Cancel, Confirm: Boolean);
begin
  Confirm := CurPageID = wpInstalling;
end;

// Pindah disk: berkas program di tempat lama dibuang (akun dan pengaturan ada di AppData, tidak disentuh).
procedure CleanOld;
begin
  if (MovedFrom = '') or not FileExists(MovedFrom + '\NinoNime.exe') then Exit;
  DelTree(MovedFrom + '\app', True, True, True);
  DelTree(MovedFrom + '\runtime', True, True, True);
  DelTree(MovedFrom + '\NinoNime.*', False, True, False);
  DelTree(MovedFrom + '\unins0*', False, True, False);
  RemoveDir(MovedFrom);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  MovedFrom := RemoveBackslash(OldDir);
  if CompareText(MovedFrom, RemoveBackslash(ExpandConstant('{app}'))) = 0 then MovedFrom := '';
  Result := '';
  if StopApp then RemoveMsi else Result := 'NinoNime masih berjalan. Tutup dulu aplikasinya, lalu coba lagi.';
end;

procedure CurStepChanged(Step: TSetupStep);
begin
  if Step <> ssPostInstall then Exit;
  Finished := True;
  CleanOld;
  if Gui and not WantStart then DeleteFile(ExpandConstant('{autodesktop}\NinoNime.lnk'));
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usUninstall then StopApp;
end;
