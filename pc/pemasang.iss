; Pemasang NinoNime PC (Inno Setup). Dibangun oleh .github/workflows/pc.yml: iscc /DNinoVer=1.2.3 pemasang.iss
#ifndef NinoVer
  #define NinoVer "0.0.0"
#endif
; ruang yang dibutuhkan, dibulatkan ke atas per 10 MB
#define NeedMB ((FileSize("dist\app\NinoNimePC.exe") + FileSize("dist\app\mpv\mpv.exe")) / 1048576 / 10 + 1) * 10
[Setup]
AppId={{6C1B0D2E-6E0B-4C62-9C0F-7D9B3B1C5A21}
AppName=NinoNime PC
AppVersion={#NinoVer}
AppPublisher=NinoNime
DefaultDirName={localappdata}\Programs\NinoNime PC
DisableProgramGroupPage=yes
DisableWelcomePage=no
DisableDirPage=no
DisableReadyPage=yes
DirExistsWarning=no
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=dist
OutputBaseFilename=NinoNime-PC-Setup
SetupIconFile=ikon.ico
UninstallDisplayIcon={app}\NinoNimePC.exe
WizardStyle=modern
WizardResizable=no
Compression=lzma2
SolidCompression=yes
CloseApplications=no
; pilihan baru (firewall) harus tetap tercentang saat memperbarui versi lama
UsePreviousTasks=no

[Tasks]
Name: autostart; Description: "Jalankan diam-diam saat Windows menyala (supaya Cast cukup sekali ketuk)"

Name: firewall; Description: "Izinkan di firewall Windows (perlu persetujuan admin, hanya untuk jaringan rumah)"

[Files]
Source: "dist\app\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion

[Icons]
Name: "{autoprograms}\NinoNime PC"; Filename: "{app}\NinoNimePC.exe"

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "NinoNime PC"; ValueData: """{app}\NinoNimePC.exe"" -tray"; Check: Wants('autostart'); Flags: uninsdeletevalue

[Run]
Filename: "{app}\NinoNimePC.exe"; Description: "Buka NinoNime PC"; Flags: nowait postinstall skipifsilent
Filename: "{app}\NinoNimePC.exe"; Parameters: "-diperbarui"; Flags: nowait; Check: IsUpdate

#include "pemasang\tampilan.iss"

[UninstallDelete]
Type: filesandordirs; Name: "{userappdata}\NinoNime PC"
Type: files; Name: "{app}\NinoNimePC.exe.*"

[Code]
// dijalankan oleh aplikasi sendiri saat update (pc/update/update.go)
function IsUpdate: Boolean;
begin
  Result := ExpandConstant('{param:UPDATE|0}') = '1';
end;

procedure StopApp;
var R, I: Integer;
begin
  // minta tutup baik-baik dulu (mpv ikut ditutupnya). Tanpa /t: saat update, pemasang ini sendiri anak dari aplikasinya
  for I := 1 to 16 do begin
    if not Exec(ExpandConstant('{sys}\taskkill.exe'), '/im NinoNimePC.exe', '', SW_HIDE, ewWaitUntilTerminated, R) or (R <> 0) then Exit;
    Sleep(500);
  end;
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /im NinoNimePC.exe', '', SW_HIDE, ewWaitUntilTerminated, R);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /im mpv.exe /fi "WINDOWTITLE eq NinoNime PC*"', '', SW_HIDE, ewWaitUntilTerminated, R);
end;

// Folder pemasangan sebelumnya, atau '' bila belum pernah dipasang.
function OldDir: String;
begin
  if not RegQueryStringValue(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Uninstall\{6C1B0D2E-6E0B-4C62-9C0F-7D9B3B1C5A21}_is1', 'Inno Setup: App Path', Result) then Result := '';
end;

var MovedFrom: String;

// Pilihan di jendela pemasang; mode senyap memakai /TASKS seperti biasa.
function Wants(Task: String): Boolean;
begin
  if not Gui then Result := WizardIsTaskSelected(Task)
  else if Task = 'autostart' then Result := WantStart
  else Result := WantFire;
end;

procedure InitializeWizard;
begin
  StartUi;
  // memasang ulang: pilihan jalan otomatis yang sekarang dipertahankan
  if Gui and (OldDir <> '') then WantStart := RegValueExists(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Run', 'NinoNime PC');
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

// Pindah disk: berkas program di tempat lama dibuang (data dan HP yang sudah tersambung ada di AppData, tidak disentuh).
procedure CleanOld;
begin
  if (MovedFrom = '') or not FileExists(MovedFrom + '\NinoNimePC.exe') then Exit;
  DelTree(MovedFrom + '\mpv', True, True, True);
  DelTree(MovedFrom + '\NinoNimePC.exe*', False, True, False);
  DelTree(MovedFrom + '\unins0*', False, True, False);
  DeleteFile(MovedFrom + '\LISENSI-MPV.txt');
  RemoveDir(MovedFrom);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  MovedFrom := RemoveBackslash(OldDir);
  if CompareText(MovedFrom, RemoveBackslash(ExpandConstant('{app}'))) = 0 then MovedFrom := '';
  StopApp;
  Result := '';
end;

// Tanpa aturan ini Windows bisa menahan sambungan dari HP walau PC terlihat saat dicari (mis. jaringan bertipe Publik, atau
// pertanyaan firewall pernah ditolak). Aturan lama untuk program ini dibuang dulu karena "blokir" selalu menang atas "izinkan".
procedure AllowFirewall;
var R: Integer; Net, Exe: String;
begin
  Net := ExpandConstant('{sys}\netsh.exe') + ' advfirewall firewall ';
  Exe := ExpandConstant('{app}\NinoNimePC.exe');
  if (MovedFrom = '') and Exec(ExpandConstant('{sys}\netsh.exe'), 'advfirewall firewall show rule name="NinoNime PC"', '', SW_HIDE, ewWaitUntilTerminated, R) and (R = 0) then Exit;
  ShellExec('runas', ExpandConstant('{cmd}'),
    '/d /c "' + Net + 'delete rule name=all dir=in program="' + Exe + '" & ' + Net + 'delete rule name="NinoNime PC" & ' + Net + 'add rule name="NinoNime PC" dir=in action=allow program="' + Exe + '" profile=any remoteip=localsubnet"',
    '', SW_HIDE, ewWaitUntilTerminated, R);
end;

procedure CurStepChanged(Step: TSetupStep);
begin
  if Step <> ssPostInstall then Exit;
  CleanOld;
  if Gui and not WantStart then RegDeleteValue(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Run', 'NinoNime PC');
  if Wants('firewall') then AllowFirewall;
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usUninstall then StopApp;
end;
