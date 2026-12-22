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

[Tasks]
Name: autostart; Description: "Jalankan diam-diam saat Windows menyala (supaya Cast cukup sekali ketuk)"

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

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usUninstall then StopApp;
end;
