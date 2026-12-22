# m4rs バージョニング

Windows独自版の表示形式は `{upstream-version}+m4rs.r{revision}`。初回は `2.8.0+m4rs.r1`。

- 上流バージョンは `gradle/libs.versions.toml` の `version-name` と `version-code` を維持。
- 独自Revisionは `gradle.properties` の `m4rsRevision` を正の整数で管理。ビルド時にBuildKonfigへ埋め込む。正式リリース単位で増分し、上流更新時は1に戻す。
- WindowsのSettings/Credit画面に合成バージョンを表示。Android、iOS、Linux、macOSは従来の表示を維持。
- 上流バージョンを内部のデータ管理や既存の数値パッケージバージョンに使用。Windows独自版では公式アップデートのチェックを停止し、Settingsに独自リリースページへのリンクを表示。
- SemVerのBuild Metadataは優先順位に影響しないため、独自更新機構では上流バージョンとRevisionを個別比較する（Phase 3.1）。
- `2.9.0+m4rs.r1` の配布予定タグは `v2.9.0+m4rs.r1`。MSI ProductVersion は `2.9.1`、WinGet PackageVersion は `2.9.0.1`。

## QA

WindowsでSettingsとCredit画面の表示が一致し、上流更新通知が出ないこと、既存設定・Companion APIが維持されることを確認する。
