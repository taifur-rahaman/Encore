; Encore's Windows installer. Build: ISCC /DAppDir=<built Encore folder> /DOutDir=<folder> /DEncVer=1.0.0 encore.iss
#ifdef Test
  #define Name "Encore Test"
  #define Id "{{1C1E3E0A-9C1B-4B0E-8E0B-0A5B9D3C7F11}"
#else
  #define Name "Encore"
  #define Id "{{6D0B1D0E-6B7E-4C55-9A53-E4C02E91A7B5}"
#endif

[Setup]
AppId={#Id}
AppName={#Name}
AppVersion={#EncVer}
AppPublisher=Taifur Rahaman
AppPublisherURL=https://github.com/taifur-rahaman/Encore
DefaultDirName={localappdata}\Programs\{#Name}
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
OutputDir={#OutDir}
OutputBaseFilename=Encore-Setup
SetupIconFile={#Icon}
UninstallDisplayIcon={app}\Encore.exe
; An update inside the app swaps the whole program folder, so the uninstaller lives beside it.
UninstallFilesDir={localappdata}\Programs\{#Name} Setup
LicenseFile={#License}
#ifdef Fast
Compression=zip/1
#else
Compression=lzma2/max
SolidCompression=yes
#endif
WizardStyle=modern
CloseApplications=yes

[InstallDelete]
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#AppDir}\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion

[Tasks]
Name: desktopicon; Description: "Put Encore on the desktop"

[Icons]
Name: "{userprograms}\{#Name}"; Filename: "{app}\Encore.exe"
Name: "{userdesktop}\{#Name}"; Filename: "{app}\Encore.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\Encore.exe"; Description: "Open Encore"; Flags: nowait postinstall skipifsilent
