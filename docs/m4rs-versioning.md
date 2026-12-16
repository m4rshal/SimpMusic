# m4rs バージョニング

Windows独自版の表示形式は `{upstream-version}+m4rs.r{revision}`。初回は `2.8.0+m4rs.r1`。

- 上流バージョンは `gradle/libs.versions.toml` の `version-name` と `version-code` を維持。
- 独自Revisionは `gradle.properties` の `m4rsRevision` を正の整数で管理。ビルド時にBuildKonfigへ埋め込む。正式リリース単位で増分し、上流更新時は1に戻す。
- WindowsのSettings/Credit画面に合成バージョンを表示。Android、iOS、Linux、macOSは従来の表示を維持。
- 上流バージョンを内部のデータ管理や既存の数値パッケージバージョンに使用。Windows独自版では公式アップデートのチェックを停止し、Settingsに独自リリースページへのリンクを表示。
- SemVerのBuild Metadataは優先順位に影響しないため、独自更新機構では上流バージョンとRevisionを個別比較する（Phase 3.1）。
- Gitタグは `v2.8.0+m4rs.r1` を予定。正式配布まではタグを作らない。MSI識別子・数値バージョン・成果物命名はPhase 3.0で対応。

## QA

WindowsでSettingsとCredit画面の表示が一致し、上流更新通知が出ないこと、既存設定・Companion APIが維持されることを確認する。

## WinGet

Windows独自版のWinGet PackageVersionは、上流バージョンとm4rs Revisionを4要素の数値に変換する。

- Upstream: 2.8.0
- m4rs Revision: 1
- WinGet PackageVersion: 2.8.0.1
- MSI ProductVersion / DisplayVersion: 2.8.1
- Git tag: v2.8.0+m4rs.r1

MSIのProductVersionは3要素の数値制限があるため、末尾を patch × 1000 + revision とする。WinGetのPackageVersionは4要素のままにして更新順序を維持する。マニフェストのAppsAndFeaturesEntriesには実MSIから取得したProductCode、UpgradeCode、DisplayVersionを記録する。

### 生成・検証

Windows x64上でMSIを生成した後、次を実行する。

    .\scripts\new-winget-manifest.ps1 -MsiPath .\desktopApp\build\m4rs-windows\SimpMusic-v2.8.0+m4rs.r1-windows-x64.msi

    winget validate --manifest .\desktopApp\build\m4rs-windows\winget\manifests\m\m4rshal\SimpMusic\2.8.0.1

生成物はbuild配下に置き、SimpMusic本体のソース管理には含めない。MSIのProductCode、UpgradeCode、ProductVersionとSHA-256は毎回実ファイルから取得する。

### 公式WinGetへの提出

GitHub Releaseのdraftを公開し、タグv2.8.0+m4rs.r1のMSI URLが取得可能になってから提出する。draft中のuntagged URLは使わない。

    wingetcreate submit --prtitle "New version: m4rshal.SimpMusic 2.8.0.1" .\desktopApp\build\m4rs-windows\winget\manifests\m\m4rshal\SimpMusic\2.8.0.1\m4rshal.SimpMusic.yaml

WinGetコミュニティリポジトリはversion / installer / defaultLocaleの3ファイル構成を受け付ける。PRは1パッケージ・1バージョンに限定する。審査・マージ後は次のコマンドで利用できる。

    winget install --id m4rshal.SimpMusic -e
    winget upgrade --id m4rshal.SimpMusic -e
    winget uninstall --id m4rshal.SimpMusic -e

ローカルマニフェストのinstallはLocalManifestFiles設定が必要で、管理者権限での有効化が要求される。公式リポジトリに登録された後はこの設定は不要。