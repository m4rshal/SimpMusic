# Windows x64 配布パッケージ（m4rs）

Phase 3.0.1: 既存の Compose Desktop / jpackage app image を ZIP 化する。
インストーラー、署名、自動起動は後続工程。正式公開はまだ行わない。

## ビルド

Windows x64 / PowerShell 5.1 以上 / JDK 21 / Git を使用する。
SimpMusic を完全終了し、親リポジトリを clean にして、core の固定コミットを取得する。

```powershell
git submodule update --init --recursive
.\scripts\package-windows.ps1
```

必要なら `-PrepareNatives` で upstream の native 準備タスクを実行する。
配布スクリプトは Output Gain の Runtime パッチと再生復旧パッチを適用する。Gradle から直接ビルドする場合は `./scripts/set-desktop-playback-recovery.ps1` で再生復旧パッチを適用できる。
スクリプトは core のローカルパッチを残す（既存の開発手順と同じ）。

## 成果物

`desktopApp/build/m4rs-windows/` に以下を出力する。

- `SimpMusic-v2.9.0+m4rs.r1-windows-x64.zip`
- 同名の `.zip.sha256`
- 同名の展開済みディレクトリ

バージョンは gradle/libs.versions.toml と gradle.properties から取得する。
ZIP は EXE・app・runtime・native DLL をまとめて収録する。ユーザーデータや認証情報を意図的に同梱しない。
これはランタイム同梱 ZIP であり、ユーザーデータをディレクトリ内に保存する portable モードではない。

## QA

- ZIP を別ディレクトリに展開し SimpMusic.exe を起動
- Java / mpv の個別インストール不要で再生できることをクリーン環境で確認
- Output Gain、Repeat、Companion API、Stream Deck 接続を確認
- build-info.json と SHA256 を確認
- 既存データと設定が保持されることを確認

正式公開前に、依存ライブラリのライセンス・再配布条件・対応ソースの提供方法を確認する。
この段階の ZIP にはプロジェクト LICENSE とソース情報を含めるが、第三者ライセンスの完全な監査は未完了。

## Phase 3.0.2: MSI インストーラー

JDK 21 と WiX 3.x (candle.exe / light.exe を PATH に追加) を使用する。

```powershell
.\scripts\package-windows.ps1 -Msi
```

ZIP に加え同名の MSI と MSI SHA256 を生成する。ユーザー単位インストール、インストール先選択、ショートカット選択、固定 UpgradeCode を使用する。署名は未実施。
MSI ProductVersion は upstream の major.minor.(patch * 1000 + revision) とし、2.8.0+m4rs.r1 は 2.8.1、r2 は 2.8.2、2.8.1+m4rs.r1 は 2.8.1001 となる。major/minor は 0–255、patch は 0–64、revision は 1–999。範囲外はビルドを拒否する。アプリ表示と配布ファイル名は従来の fork バージョンを維持する。

QA: インストール、起動、再生、ショートカット、アンインストール後のユーザーデータ保持、将来の上位バージョンへの更新を検証する。既存の ZIP は削除しない。実際の MSI の動作および再配布条件は正式公開前に確認する。

## WinGet 標準配布方針

独自アップデーターは実装せず、WinGet を標準更新経路とする。GitHub Releases の MSI / ZIP 手動配布も継続する。
候補 ID は `m4rshal.SimpMusic`（未登録）。MSI 生成時に実ファイルの ProductCode、UpgradeCode、Manufacturer、ProductVersion、SHA256 から3ファイルの manifest を生成する。
WinGet PackageVersion は x.y.z.r、MSI DisplayVersion は x.y.(z*1000+r) として対応付ける。

```powershell
.\scripts\package-windows.ps1 -Msi
winget validate --manifest .\desktopApp\build\m4rs-windows\winget\manifests\m\m4rshal\SimpMusic\2.9.0.1
```

生成先 URL は正式リリースまで未公開。公開後に URL とハッシュを確認し、Windows Sandbox 等でローカル manifest のインストール、アンインストール、異なるリビジョン間の更新を試験する。
ローカル manifest のインストールには WinGet の LocalManifestFiles 設定が必要な場合がある。テスト環境のみで有効化する。
正式登録は microsoft/winget-pkgs への PR と審査後。現段階では登録・公開・CI の自動送信は行わない。

ロードマップ: 3.0.2 MSI QA → 3.0.3 自動起動 → 3.0.4 クリーン環境検証 → 3.0.5 GitHub Release → 3.1.1 manifest 生成 → 3.1.2 WinGet 実機検証 → 3.1.3 登録 → 3.1.4 CI 自動化。
