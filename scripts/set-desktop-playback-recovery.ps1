$ErrorActionPreference = 'Stop'
$core = Join-Path (Split-Path -Parent $PSScriptRoot) 'core'
$patch = Join-Path $PSScriptRoot 'windows/playback-recovery.patch'
$source = 'media/media-jvm/src/main/java/com/simpmusic/media_jvm/mpv/MpvPlayerAdapter.kt'
$index = Select-String -LiteralPath $patch -Pattern '^index ([a-f0-9]{40})\.\.([a-f0-9]{40}) ' | Select-Object -First 1
if ($null -eq $index) { throw 'Playback recovery patch is missing its blob identifiers.' }
$original, $patched = $index.Matches[0].Groups[1].Value, $index.Matches[0].Groups[2].Value
$base = & git -C $core rev-parse "HEAD:$source"
if ($LASTEXITCODE -ne 0 -or $base -ne $original) { throw 'Playback recovery patch does not match Core.' }
$actual = & git -C $core hash-object "--path=$source" -- $source
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the Core playback adapter.' }
if ($actual -eq $patched) { return }
if ($actual -ne $original) { throw 'Unexpected local changes in the Core playback adapter.' }

& git -C $core apply --check -- $patch
if ($LASTEXITCODE -ne 0) { throw 'Playback recovery patch does not match Core.' }
& git -C $core apply -- $patch
if ($LASTEXITCODE -ne 0) { throw 'Cannot apply the playback recovery patch.' }
