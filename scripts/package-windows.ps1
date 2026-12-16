[CmdletBinding()]
param([switch]$PrepareNatives)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT' -or [Environment]::Is64BitOperatingSystem -eq $false -or $env:PROCESSOR_ARCHITECTURE -ne 'AMD64') {
    throw 'Run on Windows x64 with x64 PowerShell.'
}
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    $versionLine = Get-Content 'gradle/libs.versions.toml' | Where-Object { $_ -match '^version-name\s*=' }
    if ($versionLine -notmatch '^version-name\s*=\s*"([^"]+)"') { throw 'Cannot determine upstream version.' }
    $upstream = $Matches[1]
    $revisionLine = Get-Content 'gradle.properties' | Where-Object { $_ -match '^m4rsRevision\s*=' }
    if ($revisionLine -notmatch '^m4rsRevision\s*=\s*([1-9][0-9]*)\s*$') { throw 'Cannot determine fork revision.' }
    $version = "$upstream+m4rs.r$($Matches[1])"
    $name = "SimpMusic-v$version-windows-x64"
    $core = & git -C core rev-parse HEAD
    if ($LASTEXITCODE -ne 0) { throw 'Initialize core submodule first.' }
    $pinned = & git rev-parse HEAD:core
    if ($LASTEXITCODE -ne 0 -or $core -ne $pinned) { throw 'Core checkout must match the pinned submodule.' }
    $commit = & git rev-parse HEAD
    if ($LASTEXITCODE -ne 0) { throw 'Cannot determine source commit.' }
    $dirty = @(& git status --porcelain --ignore-submodules=dirty)
    if ($LASTEXITCODE -ne 0 -or $dirty.Count -ne 0) { throw 'Commit or stash parent repository changes before packaging.' }
    $coreChanges = @(& git -C core status --porcelain)
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect core working tree.' }
    foreach ($change in $coreChanges) {
        # IDE/compiler output is not a tracked source modification.
        if ($change -match '^\?\? media/(media-jvm|media-jvm-ui)/bin/
        if ($change -ne ' M media/media-jvm/src/main/java/com/simpmusic/media_jvm/mpv/MpvPlayer.kt') { throw "Unexpected core change: $change" }
    }
    & "$PSScriptRoot/set-desktop-output-limit.ps1" -Runtime
    if ($PrepareNatives -or -not (Test-Path 'mpv-natives/windows-x64/libmpv-2.dll')) {
        & .\gradlew.bat :composeApp:mpvSetupAll --no-configuration-cache
        if ($LASTEXITCODE -ne 0) { throw 'Native preparation failed.' }
    }
    if (-not (Test-Path 'mpv-natives/windows-x64/libmpv-2.dll')) { throw 'Windows x64 libmpv missing.' }
    & .\gradlew.bat :desktopApp:createDistributable --no-configuration-cache
    if ($LASTEXITCODE -ne 0) { throw 'Distributable build failed.' }
    $image = Join-Path $root 'desktopApp/build/compose/binaries/main/app/SimpMusic'
    foreach ($required in 'SimpMusic.exe','app','runtime/bin/java.dll') {
        if (-not (Test-Path (Join-Path $image $required))) { throw "Missing app image component: $required" }
    }
    if (-not (Get-ChildItem $image -Recurse -File -Filter 'libmpv-2.dll' | Select-Object -First 1)) { throw 'Packaged libmpv missing.' }
    $out = Join-Path $root 'desktopApp/build/m4rs-windows'
    $stage = Join-Path $out $name
    New-Item -ItemType Directory -Force $out | Out-Null
    if (Test-Path $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
    Copy-Item -LiteralPath $image -Destination $stage -Recurse
    Copy-Item -LiteralPath 'LICENSE' -Destination (Join-Path $stage 'LICENSE')
    $metadata = [ordered]@{
        version = $version
        platform = 'windows-x64'
        sourceCommit = $commit
        coreCommit = $core
        corePatch = 'scripts/set-desktop-output-limit.ps1 -Runtime'
        sourceRepository = 'https://github.com/m4rshal/SimpMusic'
        coreRepository = 'https://github.com/maxrave-dev/core'
        builtAtUtc = [DateTime]::UtcNow.ToString('o')
    }
    $metadata | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $stage 'build-info.json') -Encoding UTF8
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = Join-Path $out "$name.zip"
    if (Test-Path $zip) { Remove-Item -LiteralPath $zip -Force }
    [IO.Compression.ZipFile]::CreateFromDirectory($stage,$zip,[IO.Compression.CompressionLevel]::Optimal,$true)
    $hash = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLowerInvariant()
    "$hash  $name.zip" | Set-Content -LiteralPath "$zip.sha256" -Encoding ASCII
    Write-Host "Package: $zip"
    Write-Host "SHA256: $hash"
} finally { Pop-Location }
) { continue }
        if ($change -ne ' M media/media-jvm/src/main/java/com/simpmusic/media_jvm/mpv/MpvPlayer.kt') { throw "Unexpected core change: $change" }
    }
    & "$PSScriptRoot/set-desktop-output-limit.ps1" -Runtime
    if ($PrepareNatives -or -not (Test-Path 'mpv-natives/windows-x64/libmpv-2.dll')) {
        & .\gradlew.bat :composeApp:mpvSetupAll --no-configuration-cache
        if ($LASTEXITCODE -ne 0) { throw 'Native preparation failed.' }
    }
    if (-not (Test-Path 'mpv-natives/windows-x64/libmpv-2.dll')) { throw 'Windows x64 libmpv missing.' }
    & .\gradlew.bat :desktopApp:createDistributable --no-configuration-cache
    if ($LASTEXITCODE -ne 0) { throw 'Distributable build failed.' }
    $image = Join-Path $root 'desktopApp/build/compose/binaries/main/app/SimpMusic'
    foreach ($required in 'SimpMusic.exe','app','runtime/bin/java.dll') {
        if (-not (Test-Path (Join-Path $image $required))) { throw "Missing app image component: $required" }
    }
    if (-not (Get-ChildItem $image -Recurse -File -Filter 'libmpv-2.dll' | Select-Object -First 1)) { throw 'Packaged libmpv missing.' }
    $out = Join-Path $root 'desktopApp/build/m4rs-windows'
    $stage = Join-Path $out $name
    New-Item -ItemType Directory -Force $out | Out-Null
    if (Test-Path $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
    Copy-Item -LiteralPath $image -Destination $stage -Recurse
    Copy-Item -LiteralPath 'LICENSE' -Destination (Join-Path $stage 'LICENSE')
    $metadata = [ordered]@{
        version = $version
        platform = 'windows-x64'
        sourceCommit = $commit
        coreCommit = $core
        corePatch = 'scripts/set-desktop-output-limit.ps1 -Runtime'
        sourceRepository = 'https://github.com/m4rshal/SimpMusic'
        coreRepository = 'https://github.com/maxrave-dev/core'
        builtAtUtc = [DateTime]::UtcNow.ToString('o')
    }
    $metadata | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $stage 'build-info.json') -Encoding UTF8
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = Join-Path $out "$name.zip"
    if (Test-Path $zip) { Remove-Item -LiteralPath $zip -Force }
    [IO.Compression.ZipFile]::CreateFromDirectory($stage,$zip,[IO.Compression.CompressionLevel]::Optimal,$true)
    $hash = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLowerInvariant()
    "$hash  $name.zip" | Set-Content -LiteralPath "$zip.sha256" -Encoding ASCII
    Write-Host "Package: $zip"
    Write-Host "SHA256: $hash"
} finally { Pop-Location }
