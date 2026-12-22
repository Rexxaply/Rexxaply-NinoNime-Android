; Tampilan pemasang NinoNime PC: jendela tanpa bingkai yang digambar sendiri dengan GDI+ (bawaan Windows).
; Pekerjaan memasangnya tetap milik Inno Setup; berkas ini hanya menutupi wizard aslinya dan menekan tombolnya.
; Mode senyap (update otomatis) tidak menjalankan apa pun dari sini.
; Dipakai dua pemasang: pc/pemasang.iss (penerima Cast) dan desktop/pemasang.iss (aplikasi penuh), yang mengisi tulisannya lewat #define di bawah.
#ifndef AppLabel
  #define AppLabel "NinoNime PC"
#endif
#ifndef TagLine
  #define TagLine "Tonton dari HP, tampil di layar PC"
#endif
#ifndef DoneLine
  #define DoneLine "Buka NinoNime di HP, lalu pilih ikon Cast"
#endif
#ifndef Tick1
  #define Tick1 "Jalankan otomatis saat Windows menyala"
#endif
; kosong = hanya satu pilihan
#ifndef Tick2nd
  #define Tick2nd "Izinkan sambungan dari HP (perlu izin admin)"
#endif
[Files]
Source: "pemasang\latar.jpg"; Flags: dontcopy
Source: "pemasang\tirai.png"; Flags: dontcopy
Source: "pemasang\logo.png"; Flags: dontcopy
Source: "pemasang\ikon.png"; Flags: dontcopy
Source: "cast\tampilan\huruf\PlusJakartaSans-Regular.ttf"; Flags: dontcopy
Source: "cast\tampilan\huruf\PlusJakartaSans-Bold.ttf"; Flags: dontcopy

[Messages]
SetupAppTitle=Pemasang {#AppLabel}
SetupWindowTitle=Pemasang %1
ExitSetupTitle=Batalkan pemasangan
ExitSetupMessage=Pemasangan belum selesai. Kalau keluar sekarang, {#AppLabel} tidak terpasang.%n%nKeluar dari pemasang?
BrowseDialogTitle=Pilih folder
BrowseDialogLabel=Pilih folder untuk {#AppLabel}, lalu klik OK.

[Code]
type
  TGdipStart = record Version, Callback, NoThread, NoCodecs: LongWord; end;
  TRectF = record X, Y, W, H: Single; end;
  TPt = record X, Y: Integer; end;
  TZone = record Id, X, Y, W, H: Integer; end;
  TMatrix = array[0..24] of Single;
  TDisk = record Root, Name: String; Free, Total: Int64; end;

const
  WIN_W = 780;
  WIN_H = 480;
  NEED_MB = {#NeedMB};
  APP_FOLDER = '{#AppLabel}';
  C_BG = $0B1018; C_S1 = $141B27; C_S2 = $1C2533; C_LINE = $273244;
  C_TX = $F2F4F8; C_MU = $A3ACBD; C_SOFT = $C9D0DC; C_RED = $E0242B; C_GOLD = $F2B33D; C_WHITE = $FFFFFF;
  COVERS = 24;                       // sampul yang diminta; di bawah COVERS_MIN latar bawaan tetap dipakai
  COVERS_MIN = 12;
  COVER_HOST = 'https://s4.anilist.co/';
  scrStart = 0; scrDisk = 1; scrWork = 2; scrDone = 3;
  zClose = 1; zMin = 2; zMain = 10; zBack = 11; zDisk = 20; zFolder = 30; zAuto = 40; zFire = 41;

function GdiplusStartup(var Token: LongWord; var Input: TGdipStart; Output: LongWord): Integer; external 'GdiplusStartup@gdiplus.dll stdcall';
procedure GdiplusShutdown(Token: LongWord); external 'GdiplusShutdown@gdiplus.dll stdcall';
function GdipCreateFromHDC(DC: LongWord; var G: LongWord): Integer; external 'GdipCreateFromHDC@gdiplus.dll stdcall';
function GdipDeleteGraphics(G: LongWord): Integer; external 'GdipDeleteGraphics@gdiplus.dll stdcall';
function GdipSetSmoothingMode(G: LongWord; Mode: Integer): Integer; external 'GdipSetSmoothingMode@gdiplus.dll stdcall';
function GdipSetPixelOffsetMode(G: LongWord; Mode: Integer): Integer; external 'GdipSetPixelOffsetMode@gdiplus.dll stdcall';
function GdipSetInterpolationMode(G: LongWord; Mode: Integer): Integer; external 'GdipSetInterpolationMode@gdiplus.dll stdcall';
function GdipSetTextRenderingHint(G: LongWord; Mode: Integer): Integer; external 'GdipSetTextRenderingHint@gdiplus.dll stdcall';
function GdipLoadImageFromFile(Name: String; var Image: LongWord): Integer; external 'GdipLoadImageFromFile@gdiplus.dll stdcall';
function GdipDisposeImage(Image: LongWord): Integer; external 'GdipDisposeImage@gdiplus.dll stdcall';
function GdipDrawImageRectI(G, Image: LongWord; X, Y, W, H: Integer): Integer; external 'GdipDrawImageRectI@gdiplus.dll stdcall';
function GdipCreateBitmapFromScan0(W, H, Stride, Format: Integer; Scan: LongWord; var Image: LongWord): Integer; external 'GdipCreateBitmapFromScan0@gdiplus.dll stdcall';
function GdipGetImageGraphicsContext(Image: LongWord; var G: LongWord): Integer; external 'GdipGetImageGraphicsContext@gdiplus.dll stdcall';
function GdipTranslateWorldTransform(G: LongWord; X, Y: Single; Order: Integer): Integer; external 'GdipTranslateWorldTransform@gdiplus.dll stdcall';
function GdipRotateWorldTransform(G: LongWord; Angle: Single; Order: Integer): Integer; external 'GdipRotateWorldTransform@gdiplus.dll stdcall';
function GdipGraphicsClear(G, Color: LongWord): Integer; external 'GdipGraphicsClear@gdiplus.dll stdcall';
function GdipCreateImageAttributes(var Attr: LongWord): Integer; external 'GdipCreateImageAttributes@gdiplus.dll stdcall';
function GdipDisposeImageAttributes(Attr: LongWord): Integer; external 'GdipDisposeImageAttributes@gdiplus.dll stdcall';
function GdipSetImageAttributesColorMatrix(Attr: LongWord; Kind: Integer; Enable: Integer; var M: TMatrix; Gray: LongWord; Flags: Integer): Integer; external 'GdipSetImageAttributesColorMatrix@gdiplus.dll stdcall';
function GdipDrawImageRectRectI(G, Image: LongWord; X, Y, W, H, SX, SY, SW, SH, Units: Integer; Attr, Callback, Data: LongWord): Integer; external 'GdipDrawImageRectRectI@gdiplus.dll stdcall';
function GdipCreateSolidFill(Color: LongWord; var Brush: LongWord): Integer; external 'GdipCreateSolidFill@gdiplus.dll stdcall';
function GdipDeleteBrush(Brush: LongWord): Integer; external 'GdipDeleteBrush@gdiplus.dll stdcall';
function GdipCreatePen1(Color: LongWord; Width: Single; Units: Integer; var Pen: LongWord): Integer; external 'GdipCreatePen1@gdiplus.dll stdcall';
function GdipSetPenLineCap197819(Pen: LongWord; A, B, C: Integer): Integer; external 'GdipSetPenLineCap197819@gdiplus.dll stdcall';
function GdipDeletePen(Pen: LongWord): Integer; external 'GdipDeletePen@gdiplus.dll stdcall';
function GdipDrawLineI(G, Pen: LongWord; X1, Y1, X2, Y2: Integer): Integer; external 'GdipDrawLineI@gdiplus.dll stdcall';
function GdipCreatePath(Mode: Integer; var Path: LongWord): Integer; external 'GdipCreatePath@gdiplus.dll stdcall';
function GdipAddPathArcI(Path: LongWord; X, Y, W, H: Integer; Start, Sweep: Single): Integer; external 'GdipAddPathArcI@gdiplus.dll stdcall';
function GdipClosePathFigure(Path: LongWord): Integer; external 'GdipClosePathFigure@gdiplus.dll stdcall';
function GdipFillPath(G, Brush, Path: LongWord): Integer; external 'GdipFillPath@gdiplus.dll stdcall';
function GdipDrawPath(G, Pen, Path: LongWord): Integer; external 'GdipDrawPath@gdiplus.dll stdcall';
function GdipDeletePath(Path: LongWord): Integer; external 'GdipDeletePath@gdiplus.dll stdcall';
function GdipNewPrivateFontCollection(var Fonts: LongWord): Integer; external 'GdipNewPrivateFontCollection@gdiplus.dll stdcall';
function GdipDeletePrivateFontCollection(var Fonts: LongWord): Integer; external 'GdipDeletePrivateFontCollection@gdiplus.dll stdcall';
function GdipPrivateAddFontFile(Fonts: LongWord; Name: String): Integer; external 'GdipPrivateAddFontFile@gdiplus.dll stdcall';
function GdipGetFontCollectionFamilyList(Fonts: LongWord; Size: Integer; var Family: LongWord; var N: Integer): Integer; external 'GdipGetFontCollectionFamilyList@gdiplus.dll stdcall';
function GdipCreateFont(Family: LongWord; Size: Single; Style, Units: Integer; var Font: LongWord): Integer; external 'GdipCreateFont@gdiplus.dll stdcall';
function GdipDeleteFont(Font: LongWord): Integer; external 'GdipDeleteFont@gdiplus.dll stdcall';
function GdipCreateStringFormat(Flags, Lang: Integer; var Fmt: LongWord): Integer; external 'GdipCreateStringFormat@gdiplus.dll stdcall';
function GdipDeleteStringFormat(Fmt: LongWord): Integer; external 'GdipDeleteStringFormat@gdiplus.dll stdcall';
function GdipSetStringFormatAlign(Fmt: LongWord; Align: Integer): Integer; external 'GdipSetStringFormatAlign@gdiplus.dll stdcall';
function GdipSetStringFormatLineAlign(Fmt: LongWord; Align: Integer): Integer; external 'GdipSetStringFormatLineAlign@gdiplus.dll stdcall';
function GdipSetStringFormatTrimming(Fmt: LongWord; Trim: Integer): Integer; external 'GdipSetStringFormatTrimming@gdiplus.dll stdcall';
function GdipDrawString(G: LongWord; Text: String; Len: Integer; Font: LongWord; var R: TRectF; Fmt, Brush: LongWord): Integer; external 'GdipDrawString@gdiplus.dll stdcall';

function GetDC(Wnd: LongWord): LongWord; external 'GetDC@user32.dll stdcall';
function ReleaseDC(Wnd, DC: LongWord): Integer; external 'ReleaseDC@user32.dll stdcall';
function GetDeviceCaps(DC: LongWord; Index: Integer): Integer; external 'GetDeviceCaps@gdi32.dll stdcall';
function BitBlt(DC: LongWord; X, Y, W, H: Integer; Src: LongWord; SX, SY: Integer; Rop: LongWord): Boolean; external 'BitBlt@gdi32.dll stdcall';
function GetCursorPos(var P: TPt): Boolean; external 'GetCursorPos@user32.dll stdcall';
function ScreenToClient(Wnd: LongWord; var P: TPt): Boolean; external 'ScreenToClient@user32.dll stdcall';
function WindowFromPoint(X, Y: Integer): LongWord; external 'WindowFromPoint@user32.dll stdcall';
function GetAsyncKeyState(Key: Integer): Integer; external 'GetAsyncKeyState@user32.dll stdcall';
function ReleaseCapture: Boolean; external 'ReleaseCapture@user32.dll stdcall';
function SetTimer(Wnd, Id, Ms, Proc: LongWord): LongWord; external 'SetTimer@user32.dll stdcall';
function KillTimer(Wnd, Id: LongWord): Boolean; external 'KillTimer@user32.dll stdcall';
function GetClassLong(Wnd: LongWord; Index: Integer): LongWord; external 'GetClassLongW@user32.dll stdcall';
function SetClassLong(Wnd: LongWord; Index: Integer; Value: LongWord): LongWord; external 'SetClassLongW@user32.dll stdcall';
function DwmSetWindowAttribute(Wnd: LongWord; Attr: Integer; var Value: Integer; Size: Integer): Integer; external 'DwmSetWindowAttribute@dwmapi.dll stdcall delayload';
function GetDriveType(Root: String): LongWord; external 'GetDriveTypeW@kernel32.dll stdcall';
function GetVolumeInformation(Root: String; Name: String; Size: LongWord; Serial, MaxLen, Flags, Fs, FsSize: LongWord): Boolean; external 'GetVolumeInformationW@kernel32.dll stdcall';

var
  Gui: Boolean;                      // False = senyap / GDI+ tidak tersedia: wizard Inno biasa yang dipakai
  Token, Fonts, FontsB, Family, FamilyB, G: LongWord;
  ImgBack, ImgNext, ImgLogo, ImgIcon: LongWord;   // ImgNext = latar dari sampul anime, muncul perlahan di atas ImgBack
  Fade, Stage, Wait, Got: Integer;                // Stage: 0 tidak mengambil, 1 menunggu daftar, 2 menunggu gambar
  Img: TBitmapImage;
  Vault: TPanel;                     // tempat tombol asli wizard disembunyikan
  Dpi, Scr, Hot, Pick, Shown, Pct, Fitted: Integer;
  Zones: array of TZone;
  Disks: array of TDisk;
  Dir, Trouble: String;
  WantStart, WantFire, MouseDown, Busy, LastSeen: Boolean;
  Timer: LongWord;

function S(N: Integer): Integer;
begin
  Result := (N * Dpi + 48) div 96;
end;

function Ink(Alpha, Rgb: LongWord): LongWord;
begin
  Result := (Alpha shl 24) or Rgb;
end;

procedure RoundPath(X, Y, W, H, R: Integer; var Path: LongWord);
var D: Integer;
begin
  GdipCreatePath(0, Path);
  D := S(R) * 2;
  X := S(X); Y := S(Y); W := S(W); H := S(H);
  if D > H then D := H;
  if D > W then D := W;
  if D < 1 then D := 1;
  GdipAddPathArcI(Path, X, Y, D, D, 180, 90);
  GdipAddPathArcI(Path, X + W - D, Y, D, D, 270, 90);
  GdipAddPathArcI(Path, X + W - D, Y + H - D, D, D, 0, 90);
  GdipAddPathArcI(Path, X, Y + H - D, D, D, 90, 90);
  GdipClosePathFigure(Path);
end;

procedure Fill(X, Y, W, H, R: Integer; Color: LongWord);
var Path, Brush: LongWord;
begin
  RoundPath(X, Y, W, H, R, Path);
  GdipCreateSolidFill(Color, Brush);
  GdipFillPath(G, Brush, Path);
  GdipDeleteBrush(Brush);
  GdipDeletePath(Path);
end;

procedure Stroke(X, Y, W, H, R: Integer; Color: LongWord; Thick: Integer);
var Path, Pen: LongWord;
begin
  RoundPath(X, Y, W, H, R, Path);
  GdipCreatePen1(Color, S(Thick), 2, Pen);
  GdipDrawPath(G, Pen, Path);
  GdipDeletePen(Pen);
  GdipDeletePath(Path);
end;

procedure Line(X1, Y1, X2, Y2: Integer; Color: LongWord; Thick: Integer);
var Pen: LongWord;
begin
  GdipCreatePen1(Color, S(Thick), 2, Pen);
  GdipSetPenLineCap197819(Pen, 2, 2, 0);
  GdipDrawLineI(G, Pen, S(X1), S(Y1), S(X2), S(Y2));
  GdipDeletePen(Pen);
end;

// Align: 0 kiri, 1 tengah, 2 kanan. Selalu satu baris, di tengah kotak secara tegak; yang kepanjangan dipotong dengan "...".
procedure Say(Text: String; X, Y, W, H, Size, Align: Integer; Bold: Boolean; Color: LongWord);
var Font, Fmt, Brush: LongWord; R: TRectF;
begin
  if Bold then GdipCreateFont(FamilyB, S(Size), 1, 2, Font) else GdipCreateFont(Family, S(Size), 0, 2, Font);
  GdipCreateStringFormat($1000, 0, Fmt);
  GdipSetStringFormatAlign(Fmt, Align);
  GdipSetStringFormatLineAlign(Fmt, 1);
  if Pos('\', Text) > 0 then GdipSetStringFormatTrimming(Fmt, 5) else GdipSetStringFormatTrimming(Fmt, 3);
  GdipCreateSolidFill(Color, Brush);
  R.X := S(X); R.Y := S(Y); R.W := S(W); R.H := S(H);
  GdipDrawString(G, Text, Length(Text), Font, R, Fmt, Brush);
  GdipDeleteBrush(Brush);
  GdipDeleteStringFormat(Fmt);
  GdipDeleteFont(Font);
end;

procedure Zone(Id, X, Y, W, H: Integer);
var N: Integer;
begin
  N := GetArrayLength(Zones);
  SetArrayLength(Zones, N + 1);
  Zones[N].Id := Id; Zones[N].X := X; Zones[N].Y := Y; Zones[N].W := W; Zones[N].H := H;
end;

procedure MainButton(Text: String; Y: Integer);
var Color: LongWord;
begin
  Zone(zMain, (WIN_W - 260) div 2, Y, 260, 50);
  Color := Ink(255, C_RED);
  if Hot = zMain then Color := $FFF23A41;
  Fill((WIN_W - 260) div 2, Y, 260, 50, 25, Color);
  Say(Text, (WIN_W - 260) div 2, Y, 260, 49, 16, 1, True, Ink(255, C_WHITE));
end;

procedure AppIcon(Y: Integer);
var X: Integer;
begin
  X := (WIN_W - 112) div 2;
  Fill(X, Y, 112, 112, 28, Ink(255, C_BG));
  Stroke(X, Y, 112, 112, 28, Ink(60, C_WHITE), 1);
  GdipDrawImageRectI(G, ImgIcon, S(X + 16), S(Y + 23), S(80), S(66));
end;

function Size1(Bytes: Int64): String;
var Tenth: Int64;
begin
  Tenth := Bytes div 107374182;
  if Tenth >= 10000 then Result := IntToStr(Tenth div 10240) + ',' + IntToStr((Tenth mod 10240) * 10 div 10240) + ' TB'
  else if Tenth >= 1000 then Result := IntToStr(Tenth div 10) + ' GB'
  else Result := IntToStr(Tenth div 10) + ',' + IntToStr(Tenth mod 10) + ' GB';
end;

procedure DiskCard(I, X, Y: Integer);
var On, Tight: Boolean; Color: LongWord; Used: Integer;
begin
  Zone(zDisk + I, X, Y, 340, 72);
  On := Pick = I;
  Tight := Disks[I].Free < Int64(NEED_MB) * 1048576;
  Color := Ink(225, C_S1);
  if On then Color := $F0301820 else if Hot = zDisk + I then Color := Ink(240, C_S2);
  Fill(X, Y, 340, 72, 18, Color);
  if On then Stroke(X, Y, 340, 72, 18, Ink(255, C_RED), 2) else Stroke(X, Y, 340, 72, 18, Ink(255, C_LINE), 1);
  // gambar disk
  Color := Ink(255, C_MU);
  if On then Color := Ink(255, C_GOLD);
  Stroke(X + 20, Y + 24, 30, 24, 6, Color, 2);
  Line(X + 26, Y + 40, X + 35, Y + 40, Color, 2);
  Line(X + 43, Y + 40, X + 43, Y + 40, Color, 3);
  Say(Disks[I].Name, X + 62, Y + 9, 150, 24, 15, 0, True, Ink(255, C_TX));
  if Tight then Say('Tidak cukup', X + 210, Y + 9, 114, 24, 13, 2, False, $FFFF8E92)
  else Say(Size1(Disks[I].Free) + ' kosong', X + 200, Y + 9, 124, 24, 13, 2, False, Ink(255, C_SOFT));
  Fill(X + 64, Y + 46, 258, 6, 3, Ink(255, C_LINE));
  Used := 0;
  if Disks[I].Total > 0 then Used := ((Disks[I].Total - Disks[I].Free) * 258) div Disks[I].Total;
  if Used > 5 then Fill(X + 64, Y + 46, Used, 6, 3, Color);
end;

procedure Tick2(Text: String; Id, X, Y, W: Integer; On: Boolean);
var Color: LongWord;
begin
  Zone(Id, X, Y, W, 32);
  Color := Ink(255, C_MU);
  if Hot = Id then Color := Ink(255, C_TX);
  if On then begin
    Fill(X, Y + 6, 20, 20, 6, Ink(255, C_RED));
    Line(X + 5, Y + 16, X + 9, Y + 20, Ink(255, C_WHITE), 2);
    Line(X + 9, Y + 20, X + 15, Y + 12, Ink(255, C_WHITE), 2);
  end else Stroke(X, Y + 6, 20, 20, 6, Color, 2);
  Say(Text, X + 28, Y, W - 28, 31, 13, 0, False, Ink(255, C_TX));
end;

procedure DrawDisk;
var I, N, X, Y: Integer; Color: LongWord;
begin
  Zone(zBack, 14, 56, 100, 36);
  Color := Ink(255, C_SOFT);
  if Hot = zBack then Color := Ink(255, C_WHITE);
  Line(30, 74, 36, 68, Color, 2);
  Line(30, 74, 36, 80, Color, 2);
  Say('Kembali', 44, 60, 80, 28, 13, 0, True, Color);
  Say('Mau dipasang di disk mana?', 120, 56, WIN_W - 240, 36, 24, 1, True, Ink(255, C_WHITE));
  Say('Butuh ruang kosong ' + IntToStr(NEED_MB) + ' MB', 120, 90, WIN_W - 240, 24, 13, 1, False, Ink(255, C_SOFT));
  N := GetArrayLength(Disks);
  for I := 0 to N - 1 do begin
    X := 44 + (I mod 2) * 352;
    Y := 126 + (I div 2) * 84;
    if N <= 2 then Y := 164;
    if N = 1 then X := (WIN_W - 340) div 2;
    DiskCard(I, X, Y);
  end;
  Fill(44, 296, 692, 46, 14, Ink(225, C_S1));
  Stroke(44, 296, 692, 46, 14, Ink(255, C_LINE), 1);
  Say(Dir, 60, 296, 540, 45, 13, 0, False, Ink(255, C_TX));
  Zone(zFolder, 610, 296, 126, 46);
  Color := Ink(255, C_GOLD);
  if Hot = zFolder then Color := $FFFFD27A;
  Say('Pilih folder', 610, 296, 110, 45, 13, 2, True, Color);
  if Trouble <> '' then Say(Trouble, 44, 346, 692, 30, 13, 1, True, $FFFF8E92)
  else begin
    Tick2('{#Tick1}', zAuto, 44, 350, 330, WantStart);
#if Tick2nd != ""
    Tick2('{#Tick2nd}', zFire, 396, 350, 340, WantFire);
#endif
  end;
  MainButton('Pasang', 402);
end;

// Menggambar Image selebar jendela dengan kepekatan Alpha 0..100.
procedure DrawBack(Image: LongWord; Alpha: Integer);
var M: TMatrix; Attr: LongWord; I: Integer;
begin
  if Alpha >= 100 then begin
    GdipDrawImageRectI(G, Image, 0, 0, S(WIN_W), S(WIN_H));
    Exit;
  end;
  for I := 0 to 24 do M[I] := 0;
  for I := 0 to 4 do M[I * 6] := 1;
  M[18] := Alpha / 100;
  GdipCreateImageAttributes(Attr);
  GdipSetImageAttributesColorMatrix(Attr, 0, 1, M, 0, 0);
  GdipDrawImageRectRectI(G, Image, 0, 0, S(WIN_W), S(WIN_H), 0, 0, S(WIN_W), S(WIN_H), 2, Attr, 0, 0);
  GdipDisposeImageAttributes(Attr);
end;

procedure Render;
var DC, Wnd: LongWord; Color: LongWord;
begin
  if not Gui or Busy then Exit;
  Busy := True;
  SetArrayLength(Zones, 0);
  if GdipCreateFromHDC(Img.Bitmap.Canvas.Handle, G) = 0 then begin
    GdipSetInterpolationMode(G, 7);
    if (ImgNext = 0) or (Fade < 100) then DrawBack(ImgBack, 100);
    if ImgNext <> 0 then DrawBack(ImgNext, Fade);
    GdipSetSmoothingMode(G, 4);
    GdipSetPixelOffsetMode(G, 4);
    GdipSetTextRenderingHint(G, 4);
    if Scr = scrDisk then Fill(-20, -20, WIN_W + 40, WIN_H + 40, 1, Ink(120, C_BG));
    GdipDrawImageRectI(G, ImgLogo, S(20), S(14), S(97), S(26));

    Zone(zClose, WIN_W - 50, 4, 44, 44);
    Color := Ink(255, C_SOFT);
    if Hot = zClose then Color := Ink(255, C_WHITE);
    Line(WIN_W - 34, 20, WIN_W - 22, 32, Color, 2);
    Line(WIN_W - 22, 20, WIN_W - 34, 32, Color, 2);
    Zone(zMin, WIN_W - 94, 4, 44, 44);
    Color := Ink(255, C_SOFT);
    if Hot = zMin then Color := Ink(255, C_WHITE);
    Line(WIN_W - 78, 26, WIN_W - 66, 26, Color, 2);

    case Scr of
      scrStart: begin
        AppIcon(92);
        Say('{#AppLabel}', 0, 218, WIN_W, 44, 32, 1, True, Ink(255, C_WHITE));
        Say('{#TagLine}', 0, 262, WIN_W, 28, 15, 1, False, Ink(255, C_SOFT));
        MainButton('Mulai pasang', 330);
        Say('Versi {#NinoVer}', 0, 420, WIN_W, 24, 12, 1, False, Ink(255, C_SOFT));
      end;
      scrDisk: DrawDisk;
      scrWork: begin
        AppIcon(92);
        Say('Sedang memasang {#AppLabel}', 0, 222, WIN_W, 40, 22, 1, True, Ink(255, C_WHITE));
        Fill(160, 300, 460, 8, 4, Ink(60, C_WHITE));
        if Shown > 0 then Fill(160, 300, 8 + (452 * Shown) div 1000, 8, 4, Ink(255, C_RED));
        if Shown >= 1000 then Say('Menyelesaikan...', 0, 322, WIN_W, 28, 14, 1, False, Ink(255, C_SOFT))
        else Say(IntToStr(Shown div 10) + '%', 0, 322, WIN_W, 28, 14, 1, False, Ink(255, C_SOFT));
      end;
      scrDone: begin
        AppIcon(92);
        Say('Selesai dipasang', 0, 218, WIN_W, 44, 28, 1, True, Ink(255, C_WHITE));
        Say('{#DoneLine}', 0, 262, WIN_W, 28, 15, 1, False, Ink(255, C_SOFT));
        MainButton('Buka {#AppLabel}', 330);
      end;
    end;
    GdipDeleteGraphics(G);
  end;
  // langsung ke layar supaya tidak berkedip; WM_PAINT berikutnya memakai gambar yang sama
  Wnd := WizardForm.Handle;
  DC := GetDC(Wnd);
  BitBlt(DC, 0, 0, S(WIN_W), S(WIN_H), Img.Bitmap.Canvas.Handle, 0, 0, $00CC0020);
  ReleaseDC(Wnd, DC);
  Busy := False;
end;

function HitTest: Integer;
var P: TPt; I: Integer;
begin
  Result := 0;
  if not GetCursorPos(P) or (WindowFromPoint(P.X, P.Y) <> WizardForm.Handle) then begin Result := -1; Exit; end;
  ScreenToClient(WizardForm.Handle, P);
  for I := 0 to GetArrayLength(Zones) - 1 do
    if (P.X >= S(Zones[I].X)) and (P.X < S(Zones[I].X + Zones[I].W)) and (P.Y >= S(Zones[I].Y)) and (P.Y < S(Zones[I].Y + Zones[I].H)) then
      Result := Zones[I].Id;
end;

function Fits: Boolean;
var Free, Total: Int64; Top: String;
begin
  Top := ExtractFileDrive(Dir);
  Result := (Top <> '') and GetSpaceOnDisk64(AddBackslash(Top), Free, Total) and (Free >= Int64(NEED_MB) * 1048576);
  if not Result then Trouble := 'Ruang di disk ini tidak cukup. Pilih disk lain.';
end;

// folder yang dilindungi (mis. C:\Program Files) ketahuan di sini, bukan di tengah pemasangan
function Writable: Boolean;
var Probe: String; Old: Boolean;
begin
  Old := DirExists(Dir);
  Probe := AddBackslash(Dir) + 'uji-tulis.tmp';
  Result := ForceDirectories(Dir) and SaveStringToFile(Probe, 'x', False);
  DeleteFile(Probe);
  if not Old then RemoveDir(Dir);
  if not Result then Trouble := 'Folder ini tidak bisa ditulisi. Pilih disk atau folder lain.';
end;

procedure MatchDisk;
var I: Integer;
begin
  Pick := -1;
  for I := 0 to GetArrayLength(Disks) - 1 do
    if CompareText(ExtractFileDrive(Dir), Copy(Disks[I].Root, 1, 2)) = 0 then Pick := I;
end;

procedure ChooseDisk(I: Integer);
begin
  if (I < 0) or (I >= GetArrayLength(Disks)) then Exit;
  Trouble := '';
  Pick := I;
  // disk Windows memakai tempat biasa untuk aplikasi per pengguna; disk lain cukup satu folder di akarnya
  if CompareText(ExtractFileDrive(ExpandConstant('{localappdata}')), Copy(Disks[I].Root, 1, 2)) = 0 then
    Dir := ExpandConstant('{localappdata}\Programs\' + APP_FOLDER)
  else
    Dir := Disks[I].Root + APP_FOLDER;
end;

procedure Act(Id: Integer);
var Path: String;
begin
  case Id of
    zClose:
      if Scr = scrDone then begin
        if WizardForm.RunList.Items.Count > 0 then WizardForm.RunList.Checked[0] := False;
        WizardForm.NextButton.OnClick(WizardForm.NextButton);
        Exit;
      end else begin
        // Inno hanya mau menutup selama tombol Batal aslinya bisa dipakai, jadi dikeluarkan sebentar (di luar jendela)
        WizardForm.CancelButton.Left := -S(500);
        WizardForm.CancelButton.Parent := WizardForm;
        WizardForm.CancelButton.OnClick(WizardForm.CancelButton);
        WizardForm.CancelButton.Parent := Vault;
        Exit;
      end;
    zMin: begin SendMessage(WizardForm.Handle, $0112, $F020, 0); Exit; end;
    zBack: begin WizardForm.BackButton.OnClick(WizardForm.BackButton); Exit; end;
    zMain:
      if Scr = scrDisk then begin
        Trouble := '';
        if Fits and Writable then begin
          WizardForm.DirEdit.Text := Dir;
          WizardForm.NextButton.OnClick(WizardForm.NextButton);
          Exit;
        end;
      end else if Scr <> scrWork then begin
        WizardForm.NextButton.OnClick(WizardForm.NextButton);
        Exit;
      end;
    zFolder: begin
      Path := ExtractFileDir(Dir);
      if BrowseForFolder('Pilih folder untuk {#AppLabel}', Path, True) then begin
        // selalu di dalam foldernya sendiri supaya tidak bercampur dengan berkas lain
        if CompareText(ExtractFileName(RemoveBackslash(Path)), APP_FOLDER) <> 0 then Path := AddBackslash(Path) + APP_FOLDER;
        Dir := Path;
        Trouble := '';
        MatchDisk;
      end;
    end;
    zAuto: WantStart := not WantStart;
    zFire: WantFire := not WantFire;
  else
    if (Id >= zDisk) and (Id < zDisk + 4) then ChooseDisk(Id - zDisk);
  end;
  Render;
end;

procedure ImgClick(Sender: TObject);
var Id: Integer;
begin
  Id := HitTest;
  if Id > 0 then Act(Id);
end;

procedure KeyDown(Sender: TObject; var Key: Word; Shift: TShiftState);
begin
  case Key of
    13: Act(zMain);
    27: Act(zClose);
    37: if Scr = scrDisk then begin ChooseDisk(Pick - 1); Render; end;
    38: if Scr = scrDisk then begin ChooseDisk(Pick - 2); Render; end;
    39: if Scr = scrDisk then begin ChooseDisk(Pick + 1); Render; end;
    40: if Scr = scrDisk then begin ChooseDisk(Pick + 2); Render; end;
  end;
end;

function Curl(Args: String): Boolean;
var R: Integer;
begin
  // curl.exe bawaan Windows 10 (1803) ke atas; berjalan sendiri di latar supaya jendelanya langsung bisa dipakai
  Result := Exec(ExpandConstant('{sys}\curl.exe'), Args, ExpandConstant('{tmp}'), SW_HIDE, ewNoWait, R);
end;

// Meminta daftar anime yang sedang populer (bukan 18+) ke AniList, sumber sampul yang sama dengan aplikasi HP.
procedure AskCovers;
var Tmp: String;
begin
  Tmp := ExpandConstant('{tmp}\');
  if not SaveStringToFile(Tmp + 'minta.json', '{"query":"{Page(perPage:' + IntToStr(COVERS) + '){media(type:ANIME,sort:TRENDING_DESC,isAdult:false,genre_not_in:[\"Ecchi\",\"Hentai\"]){coverImage{medium}}}}"}', False) then Exit;
  if Curl('-q -s -f -m 12 --proto =https -H "Content-Type: application/json" -H "Accept: application/json" --data-binary "@' + Tmp + 'minta.json" -o "' + Tmp + 'daftar.json" https://graphql.anilist.co') then Stage := 1;
end;

// Hanya alamat gambar AniList yang bentuknya wajar yang boleh masuk ke berkas pengaturan curl.
function SafeUrl(Url: String): Boolean;
var I: Integer;
begin
  Result := (Pos(COVER_HOST, Url) = 1) and (Length(Url) < 200);
  for I := 1 to Length(Url) do
    if Pos(Copy(Url, I, 1), 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:/._-') = 0 then Result := False;
end;

function CoverFile(I: Integer): String;
begin
  Result := ExpandConstant('{tmp}\sampul') + IntToStr(I) + '.img';
end;

// True = daftarnya sudah lengkap diterima.
function ReadList: Boolean;
var Raw: AnsiString; Text, Url, Conf, Path: String; P: Integer;
begin
  Result := False;
  if not LoadStringFromFile(ExpandConstant('{tmp}\daftar.json'), Raw) then Exit;
  Text := Trim(String(Raw));
  if Copy(Text, Length(Text) - 3, 4) <> ']}}}' then Exit;
  Result := True;
  StringChangeEx(Text, '\/', '/', True);
  Conf := 'silent'#10'fail'#10'proto = "=https"'#10'max-time = 8'#10'max-filesize = 400000'#10;
  Got := 0;
  P := Pos('"medium":"', Text);
  while (P > 0) and (Got < COVERS) do begin
    Delete(Text, 1, P + 9);
    Url := Copy(Text, 1, Pos('"', Text) - 1);
    if SafeUrl(Url) then begin
      Path := CoverFile(Got);
      StringChangeEx(Path, '\', '/', True);
      Conf := Conf + 'url = "' + Url + '"'#10'output = "' + Path + '"'#10;
      Got := Got + 1;
    end;
    P := Pos('"medium":"', Text);
  end;
  Stage := 0;
  Path := ExpandConstant('{tmp}\sampul.txt');
  if (Got >= COVERS_MIN) and SaveStringToFile(Path, Conf, False) and Curl('-q -K "' + Path + '"') then Stage := 2;
end;

function Canvas(W, H: Integer; var G2: LongWord): LongWord;
begin
  GdipCreateBitmapFromScan0(W, H, 0, $26200A, 0, Result);
  GdipGetImageGraphicsContext(Result, G2);
  GdipSetInterpolationMode(G2, 7);
  GdipSetPixelOffsetMode(G2, 4);
  GdipGraphicsClear(G2, Ink(255, C_BG));
end;

// Mengganti Image dengan salinannya berukuran W x H; mengecilkan lalu membesarkan bertahap = buram yang halus.
procedure Resample(var Image: LongWord; W, H: Integer);
var Next, G2: LongWord;
begin
  Next := Canvas(W, H, G2);
  // dilebihkan sedikit supaya tepinya tidak bercampur dengan piksel kosong
  GdipDrawImageRectI(G2, Image, -1, -1, W + 2, H + 2);
  GdipDeleteGraphics(G2);
  GdipDisposeImage(Image);
  Image := Next;
end;

// Dinding sampul miring yang diburamkan, ditutup lapisan gelap yang sama dengan latar bawaan.
procedure BuildWall;
var Pics: array of LongWord; Veil, Wall, Pic, H: LongWord; I, N, K: Integer;
begin
  N := 0;
  for I := 0 to Got - 1 do
    if FileExists(CoverFile(I)) then
      if GdipLoadImageFromFile(CoverFile(I), Pic) = 0 then begin
        SetArrayLength(Pics, N + 1);
        Pics[N] := Pic;
        N := N + 1;
      end;
  Log('Sampul termuat: ' + IntToStr(N));
  if (N >= COVERS_MIN) and (GdipLoadImageFromFile(ExpandConstant('{tmp}\tirai.png'), Veil) = 0) then begin
    Wall := Canvas(WIN_W, WIN_H, H);
    GdipTranslateWorldTransform(H, 396, 132, 0);
    GdipRotateWorldTransform(H, -9, 0);
    for I := 0 to 35 do begin
      K := I mod 9;
      GdipDrawImageRectI(H, Pics[(I * 5 + I div N) mod N], -534 + K * 120, -258 + (I div 9) * 165, 109, 155);
    end;
    GdipDeleteGraphics(H);
    Resample(Wall, WIN_W div 2, WIN_H div 2);
    Resample(Wall, WIN_W div 4, WIN_H div 4);
    Resample(Wall, WIN_W div 6, WIN_H div 6);
    Resample(Wall, WIN_W div 4, WIN_H div 4);
    Resample(Wall, WIN_W div 2, WIN_H div 2);
    Resample(Wall, S(WIN_W), S(WIN_H));
    GdipGetImageGraphicsContext(Wall, H);
    GdipSetInterpolationMode(H, 7);
    GdipDrawImageRectI(H, Veil, -S(4), -S(4), S(WIN_W + 8), S(WIN_H + 8));
    GdipDeleteGraphics(H);
    GdipDisposeImage(Veil);
    ImgNext := Wall;
    Fade := 0;
  end;
  for I := 0 to N - 1 do GdipDisposeImage(Pics[I]);
end;

// Dipanggil tiap ~16 md dari OnTimer.
procedure FetchCovers;
begin
  if (ImgNext <> 0) and (Fade < 100) then begin
    Fade := Fade + 5;
    Render;
  end;
  if Stage = 0 then Exit;
  Wait := Wait + 1;
  if Wait mod 12 <> 0 then Exit;
  if Stage = 1 then begin
    if ReadList then Wait := 0 else if Wait > 900 then Stage := 0;
  end else if (Wait > 1200) or FileExists(CoverFile(Got - 1)) then begin
    // gambar terakhir baru saja muncul: beri satu putaran lagi supaya tertulis penuh
    if (Wait <= 1200) and not LastSeen then begin LastSeen := True; Exit; end;
    Stage := 0;
    BuildWall;
  end;
end;

// Inno mengubah ukuran jendelanya lagi saat pertama tampil, jadi dipanggil juga dari OnTimer (paling banyak beberapa kali).
procedure FitWindow;
begin
  if Fitted > 5 then Exit;
  if (WizardForm.Width <> S(WIN_W)) or (WizardForm.Height <> S(WIN_H)) then begin
    Fitted := Fitted + 1;
    WizardForm.SetBounds(WizardForm.Left + (WizardForm.Width - S(WIN_W)) div 2, WizardForm.Top + (WizardForm.Height - S(WIN_H)) div 2, S(WIN_W), S(WIN_H));
  end;
end;

procedure OnTimer(A, B, C, D: LongWord);
var Id, Step: Integer; Down: Boolean;
begin
  if Busy then Exit;
  FitWindow;
  Id := HitTest;
  Down := (GetAsyncKeyState(1) and $8000) <> 0;
  // tidak ada bilah judul: tempat kosong mana pun bisa dipakai untuk menggeser jendela
  if Down and not MouseDown and (Id = 0) then begin
    ReleaseCapture;
    PostMessage(WizardForm.Handle, $00A1, 2, 0);
  end;
  MouseDown := Down;
  if Id < 0 then Id := 0;
  if Id <> Hot then begin
    Hot := Id;
    if Id > 0 then Img.Cursor := crHandPoint else Img.Cursor := crDefault;
    Render;
  end;
  FetchCovers;
  if (Scr = scrWork) and (Shown < Pct) then begin
    Step := (Pct - Shown) div 5;
    if Step < 4 then Step := 4;
    Shown := Shown + Step;
    if Shown > Pct then Shown := Pct;
    Render;
  end;
end;

procedure FindDisks;
var I, N: Integer; Root, Name: String; Free, Total: Int64;
begin
  for I := 0 to 25 do begin
    Root := Chr(65 + I) + ':\';
    N := GetArrayLength(Disks);
    if (N < 4) and (GetDriveType(Root) = 3) and GetSpaceOnDisk64(Root, Free, Total) and (Total > 0) then begin
      Name := StringOfChar(#0, 64);
      if GetVolumeInformation(Root, Name, 64, 0, 0, 0, 0, 0) then Name := Copy(Name, 1, Pos(#0, Name + #0) - 1) else Name := '';
      if Name = '' then
        if CompareText(ExtractFileDrive(ExpandConstant('{win}')), Copy(Root, 1, 2)) = 0 then Name := 'Windows' else Name := 'Disk';
      SetArrayLength(Disks, N + 1);
      Disks[N].Root := Root;
      Disks[N].Name := Name + ' (' + Copy(Root, 1, 2) + ')';
      Disks[N].Free := Free;
      Disks[N].Total := Total;
    end;
  end;
end;

function Good(What: String; Status: Integer): Boolean;
begin
  Result := Status = 0;
  if not Result then Log('Tampilan: ' + What + ' gagal, status ' + IntToStr(Status));
end;

// Satu koleksi per berkas, dan nama keluarganya diambil dari koleksi itu sendiri (penamaannya tidak selalu sama antar versi Windows).
function LoadFont(Name: String; var List, Fam: LongWord): Boolean;
var N: Integer;
begin
  ExtractTemporaryFile(Name);
  N := 0;
  Result := (GdipNewPrivateFontCollection(List) = 0) and Good(Name, GdipPrivateAddFontFile(List, ExpandConstant('{tmp}\') + Name))
    and Good('keluarga ' + Name, GdipGetFontCollectionFamilyList(List, 1, Fam, N)) and (N = 1);
end;

function LoadArt: Boolean;
var Start: TGdipStart; Tmp: String;
begin
  Result := False;
  Start.Version := 1;
  if not Good('GDI+', GdiplusStartup(Token, Start, 0)) then Exit;
  ExtractTemporaryFile('latar.jpg');
  ExtractTemporaryFile('tirai.png');
  ExtractTemporaryFile('logo.png');
  ExtractTemporaryFile('ikon.png');
  Tmp := ExpandConstant('{tmp}\');
  if not Good('latar', GdipLoadImageFromFile(Tmp + 'latar.jpg', ImgBack)) then Exit;
  if not Good('logo', GdipLoadImageFromFile(Tmp + 'logo.png', ImgLogo)) then Exit;
  if not Good('ikon', GdipLoadImageFromFile(Tmp + 'ikon.png', ImgIcon)) then Exit;
  if not LoadFont('PlusJakartaSans-Regular.ttf', Fonts, Family) then Exit;
  if not LoadFont('PlusJakartaSans-Bold.ttf', FontsB, FamilyB) then Exit;
  Result := True;
end;

procedure StartUi;
var DC, Style: LongWord; Round: Integer;
begin
  WantStart := True;
  WantFire := True;
  if WizardSilent then Exit;
  if not LoadArt then Exit;
  Gui := True;
  Dir := RemoveBackslash(WizardDirValue);
  FindDisks;
  MatchDisk;
  DC := GetDC(0);
  Dpi := GetDeviceCaps(DC, 88);
  ReleaseDC(0, DC);

  WizardForm.BorderStyle := bsNone;
  FitWindow;
  WizardForm.Color := $18100B;
  Vault := TPanel.Create(WizardForm);
  Vault.Parent := WizardForm;
  Vault.Visible := False;
  WizardForm.OuterNotebook.Parent := Vault;
  WizardForm.NextButton.Parent := Vault;
  WizardForm.BackButton.Parent := Vault;
  WizardForm.CancelButton.Parent := Vault;
  WizardForm.Bevel.Parent := Vault;
  WizardForm.BeveledLabel.Parent := Vault;
  Img := TBitmapImage.Create(WizardForm);
  Img.Parent := WizardForm;
  Img.SetBounds(0, 0, S(WIN_W), S(WIN_H));
  Img.Bitmap.Width := S(WIN_W);
  Img.Bitmap.Height := S(WIN_H);
  Img.OnClick := @ImgClick;
  Img.OnDblClick := @ImgClick;
  WizardForm.KeyPreview := True;
  WizardForm.OnKeyDown := @KeyDown;

  Style := GetClassLong(WizardForm.Handle, -26);
  SetClassLong(WizardForm.Handle, -26, Style or $20000); // bayangan jendela
  Round := 2;
  try
    DwmSetWindowAttribute(WizardForm.Handle, 33, Round, 4); // sudut membulat, Windows 11
  except
  end;
  Render;
  AskCovers;
  Timer := SetTimer(0, 0, 16, CreateCallback(@OnTimer));
end;

procedure UiPage(CurPageID: Integer);
begin
  if not Gui then Exit;
  case CurPageID of
    wpWelcome: Scr := scrStart;
    wpSelectDir: Scr := scrDisk;
    wpFinished: Scr := scrDone;
  else Scr := scrWork;
  end;
  Render;
end;

procedure StopUi;
begin
  if Timer <> 0 then KillTimer(0, Timer);
  if Token = 0 then Exit;
  Gui := False;
  if Fonts <> 0 then GdipDeletePrivateFontCollection(Fonts);
  if FontsB <> 0 then GdipDeletePrivateFontCollection(FontsB);
  if ImgBack <> 0 then GdipDisposeImage(ImgBack);
  if ImgNext <> 0 then GdipDisposeImage(ImgNext);
  if ImgLogo <> 0 then GdipDisposeImage(ImgLogo);
  if ImgIcon <> 0 then GdipDisposeImage(ImgIcon);
  GdiplusShutdown(Token);
end;

procedure CurInstallProgressChanged(CurProgress, MaxProgress: Integer);
begin
  if MaxProgress > 0 then Pct := Int64(CurProgress) * 1000 div MaxProgress;
end;
