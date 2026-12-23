; Pemasang aplikasi NinoNime PC penuh (Inno Setup), dengan tampilan yang sama seperti pemasang penerima Cast (pc/pemasang/tampilan.iss).
; Dibangun oleh .github/workflows/desktop.yml:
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
OutputBaseFilename=NinoNime-Setup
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
Type: filesandordirs; Name: "{app}\app"; Check: HasOld
Type: filesandordirs; Name: "{app}\runtime"; Check: HasOld

[Files]
Source: "{#AppDir}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{autoprograms}\NinoNime"; Filename: "{app}\NinoNime.exe"
Name: "{autodesktop}\NinoNime"; Filename: "{app}\NinoNime.exe"; Check: WantIcon

[Run]
Filename: "{app}\NinoNime.exe"; Description: "Buka NinoNime"; Flags: nowait postinstall skipifsilent
Filename: "{app}\NinoNime.exe"; Flags: nowait; Check: IsUpdate

#include "..\pc\pemasang\tampilan.iss"

[UninstallDelete]
Type: filesandordirs; Name: "{userappdata}\NinoNime"
Type: filesandordirs; Name: "{localappdata}\NinoNime Cache"

[Code]
const UNINST = 'Software\Microsoft\Windows\CurrentVersion\Uninstall';

var MovedFrom: String;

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

procedure StopApp;
var R, I: Integer;
begin
  try
  // minta tutup baik-baik dulu supaya ukuran jendela dan riwayatnya sempat tersimpan
  for I := 1 to 10 do begin
    if not Exec(ExpandConstant('{sys}\taskkill.exe'), '/im NinoNime.exe', '', SW_HIDE, ewWaitUntilTerminated, R) or (R <> 0) then Exit;
    Sleep(500);
  end;
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /im NinoNime.exe', '', SW_HIDE, ewWaitUntilTerminated, R);
  finally
    // pemutar videonya biasanya sudah ditutup aplikasinya; kalau tertinggal, berkasnya terkunci dan tidak bisa diganti
    Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /im NinoNimeVideo.exe', '', SW_HIDE, ewWaitUntilTerminated, R);
  end;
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
begin
  StopUi;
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
  StopApp;
  RemoveMsi;
  Result := '';
end;

procedure CurStepChanged(Step: TSetupStep);
begin
  if Step <> ssPostInstall then Exit;
  CleanOld;
  if Gui and not WantStart then DeleteFile(ExpandConstant('{autodesktop}\NinoNime.lnk'));
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usUninstall then StopApp;
end;
