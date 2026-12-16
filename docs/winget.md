# WinGet配布

Package ID: m4rshal.SimpMusic

## 現在のWindowsリリース

- GitHub Release: v2.8.0+m4rs.r1（draft / prerelease）
- MSI: SimpMusic-v2.8.0+m4rs.r1-windows-x64.msi
- MSI SHA-256: dcdd468a000e30bf98af336b4aec4bd779a305dbb54c19b0d0170302e9e9d2e9
- WinGet PackageVersion: 2.8.0.1
- MSI ProductVersion / DisplayVersion: 2.8.1
- InstallerType: wix
- Scope: user
- Architecture: x64

Releaseがdraftの間はasset URLがuntagged形式のため、公式マニフェスト提出には使用しない。公開後のtag URLを使用する。

## マニフェスト生成

Windows x64環境でMSIを生成し、次を実行する。

    .\scripts\new-winget-manifest.ps1 -MsiPath .\desktopApp\build\m4rs-windows\SimpMusic-v2.8.0+m4rs.r1-windows-x64.msi

出力先:

    desktopApp/build/m4rs-windows/winget/manifests/m/m4rshal/SimpMusic/2.8.0.1/

生成される3ファイル:

- m4rshal.SimpMusic.yaml (version)
- m4rshal.SimpMusic.installer.yaml (installer)
- m4rshal.SimpMusic.locale.en-US.yaml (defaultLocale)

MSIからProductCode、UpgradeCode、ProductVersion、SHA-256を読み取り、tagとasset名のURLはWinGet向けにURLエンコードする。各YAMLにManifestTypeと一致するschema headerを付ける。

## 検証

    winget validate --manifest .\desktopApp\build\m4rs-windows\winget\manifests\m\m4rshal\SimpMusic\2.8.0.1

ローカルマニフェストをinstallする場合はLocalManifestFilesを管理者権限で有効化する必要がある。公式リポジトリへの提出後は通常のWinGet sourceから導入できるため、この設定は不要。

## 公式提出

Releaseを公開した後、tag URLから初回パッケージを作成する。

    wingetcreate new "https://github.com/m4rshal/SimpMusic/releases/download/v2.8.0%2Bm4rs.r1/SimpMusic-v2.8.0%2Bm4rs.r1-windows-x64.msi" --out .\winget-submit

ウィザードでは次を確認する。

- PackageIdentifier: m4rshal.SimpMusic
- PackageVersion: 2.8.0.1（MSI ProductVersionの2.8.1ではない）
- InstallerType: wix（WiXで生成したMSI）
- Scope: user
- Architecture: x64
- DisplayVersion: 2.8.1

MSIからProductCode、UpgradeCode、SHA-256が取得される。生成内容を確認し、最後の提出確認でGitHub PRを作成する。提出前に既存のnew-winget-manifest.ps1で生成した3ファイルと照合し、schema headerとバージョン対応が保持されていることを確認する。

次回以降はwingetcreate updateで既存PackageIdentifierを更新する。wingetcreate submitは既に作成したPRを提出するコマンドであり、新規パッケージの初回提出には使わない。

WinGet Community Repositoryは1 PRにつき1 package versionのmanifest setを受け付ける。提出PRのCIでinstaller availability、hash、silent install、uninstall detectionが検証される。
