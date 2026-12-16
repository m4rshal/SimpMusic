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
