; Pemasang NinoNime PC (Inno Setup). Dibangun oleh .github/workflows/pc.yml: iscc /DNinoVer=1.2.3 pemasang.iss
#ifndef NinoVer
  #define NinoVer "0.0.0"
#endif
[Setup]
AppId={{6C1B0D2E-6E0B-4C62-9C0F-7D9B3B1C5A21}
AppName=NinoNime PC
AppVersion={#NinoVer}
AppPublisher=NinoNime
DefaultDirName={localappdata}\Programs\NinoNime PC
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=dist
OutputBaseFilename=NinoNime-PC-Setup
SetupIconFile=ikon.ico
UninstallDisplayIcon={app}\NinoNimePC.exe
WizardStyle=modern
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
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "NinoNime PC"; ValueData: """{app}\NinoNimePC.exe"" -tray"; Tasks: autostart; Flags: uninsdeletevalue

[Run]
Filename: "{app}\NinoNimePC.exe"; Description: "Buka NinoNime PC"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{userappdata}\NinoNime PC"

[Code]
procedure StopApp;
var R: Integer;
begin
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/im NinoNimePC.exe', '', SW_HIDE, ewWaitUntilTerminated, R);
  Sleep(1500);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /t /im NinoNimePC.exe', '', SW_HIDE, ewWaitUntilTerminated, R);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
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
  if Exec(ExpandConstant('{sys}\netsh.exe'), 'advfirewall firewall show rule name="NinoNime PC"', '', SW_HIDE, ewWaitUntilTerminated, R) and (R = 0) then Exit;
  ShellExec('runas', ExpandConstant('{cmd}'),
    '/d /c "' + Net + 'delete rule name=all dir=in program="' + Exe + '" & ' + Net + 'add rule name="NinoNime PC" dir=in action=allow program="' + Exe + '" profile=any remoteip=localsubnet"',
    '', SW_HIDE, ewWaitUntilTerminated, R);
end;

procedure CurStepChanged(Step: TSetupStep);
begin
  if (Step = ssPostInstall) and WizardIsTaskSelected('firewall') then AllowFirewall;
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usUninstall then StopApp;
end;
