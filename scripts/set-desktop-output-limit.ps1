param(
    [ValidateRange(1,100)][int]$Limit = 25,
    [switch]$Restore,
    [switch]$Runtime
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$file = Join-Path $root 'core/media/media-jvm/src/main/java/com/simpmusic/media_jvm/mpv/MpvPlayer.kt'
if (-not (Test-Path -LiteralPath $file)) { throw 'Initialize the core submodule first.' }
$source = [IO.File]::ReadAllText($file)
# Preserve the upstream mixer behavior and apply independent software attenuation.
$originalA = 'setPropertyDouble("volume", fadePercent.toDouble())'
$originalB = 'setPropertyDouble("volume", master * fadePercent / 100.0)'
$patternA = 'setPropertyDouble\("volume", fadePercent\.toDouble\(\) \* [0-9]+\.0 / 100\.0\) /\* m4rshal-output-limit \*/'
$patternB = 'setPropertyDouble\("volume", master \* fadePercent / 100\.0 \* [0-9]+\.0 / 100\.0\) /\* m4rshal-output-limit \*/'
$source = [regex]::Replace($source,$patternA,$originalA)
$source = [regex]::Replace($source,$patternB,$originalB)
$runtimeA = 'setPropertyDouble("volume", fadePercent.toDouble() * (System.getProperty("simpmusic.desktop.outputLimit")?.toIntOrNull()?.coerceIn(1, 100) ?: 25) / 100.0) /* m4rshal-runtime-limit */'
$runtimeB = 'setPropertyDouble("volume", master * fadePercent / 100.0 * (System.getProperty("simpmusic.desktop.outputLimit")?.toIntOrNull()?.coerceIn(1, 100) ?: 25) / 100.0) /* m4rshal-runtime-limit */'
$source = $source.Replace($runtimeA,$originalA).Replace($runtimeB,$originalB)
foreach ($anchor in @($originalA,$originalB)) {
    if ([regex]::Matches($source,[regex]::Escape($anchor)).Count -ne 1) {
        throw "Unexpected core source; no changes written: $anchor"
    }
}
if ($Runtime -and $Restore) { throw 'Choose Runtime or Restore, not both.' }
if ($Runtime) {
    $source = $source.Replace($originalA,$runtimeA).Replace($originalB,$runtimeB)
} elseif (-not $Restore) {
    $source = $source.Replace($originalA,('setPropertyDouble("volume", fadePercent.toDouble() * {0}.0 / 100.0) /* m4rshal-output-limit */' -f $Limit))
    $source = $source.Replace($originalB,('setPropertyDouble("volume", master * fadePercent / 100.0 * {0}.0 / 100.0) /* m4rshal-output-limit */' -f $Limit))
}
[IO.File]::WriteAllText($file,$source,(New-Object System.Text.UTF8Encoding($false)))
if ($Restore) { Write-Host 'Upstream software volume restored.' }
elseif ($Runtime) { Write-Host 'Runtime output limit enabled (default 25%).' }
else { Write-Host "Desktop software output ceiling: $Limit% of mpv volume scale." }
Write-Host 'Rebuild and restart SimpMusic to apply.'
