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
Output Gain の runtime patch は毎回適用する。core の該当ファイル以外の変更は拒否する。
スクリプトは core のローカルパッチを残す（既存の開発手順と同じ）。

## 成果物

`desktopApp/build/m4rs-windows/` に以下を出力する。

- `SimpMusic-v2.8.0+m4rs.r1-windows-x64.zip`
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
