[CmdletBinding()]
param([Parameter(Mandatory=$true)][string]$MsiPath)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$msi = Get-Item -LiteralPath $MsiPath
if ($msi.Name -notmatch '^SimpMusic-v(\d+)\.(\d+)\.(\d+)\+m4rs\.r([1-9]\d*)-windows-x64\.msi$') { throw 'Unexpected MSI filename.' }
$major = [int]$Matches[1]; $minor = [int]$Matches[2]; $patch = [int]$Matches[3]; $revision = [int]$Matches[4]
if ($major -gt 255 -or $minor -gt 255 -or $patch -gt 64 -or $revision -gt 999) { throw 'Version outside supported MSI range.' }
$version = "$major.$minor.$patch.$revision"
$display = "$major.$minor.$($patch * 1000 + $revision)"
$tag = "v$major.$minor.$patch+m4rs.r$revision"
$id = 'm4rshal.SimpMusic'
$repo = 'https://github.com/m4rshal/SimpMusic'
$tagUrl = [uri]::EscapeDataString($tag)
$assetUrl = [uri]::EscapeDataString($msi.Name)
$url = "$repo/releases/download/$tagUrl/$assetUrl"
$hash = (Get-FileHash -LiteralPath $msi.FullName -Algorithm SHA256).Hash
# Read identities from the actual MSI, rather than inventing ProductCode/Publisher.
$installer = New-Object -ComObject WindowsInstaller.Installer
$db = $installer.GetType().InvokeMember('OpenDatabase','InvokeMethod',$null,$installer,@($msi.FullName,0))
function Read-MsiProperty([string]$name) {
    $sql = 'SELECT `Value` FROM `Property` WHERE `Property` = ''{0}''' -f $name
    $view = $db.GetType().InvokeMember('OpenView','InvokeMethod',$null,$db,@($sql))
    try {
        $null = $view.GetType().InvokeMember('Execute','InvokeMethod',$null,$view,$null)
        $record = $view.GetType().InvokeMember('Fetch','InvokeMethod',$null,$view,$null)
        if ($null -eq $record) { throw "MSI property missing: $name" }
        $record.GetType().InvokeMember('StringData','GetProperty',$null,$record,@(1))
    } finally {
        $null = $view.GetType().InvokeMember('Close','InvokeMethod',$null,$view,$null)
    }
}
function Quote-Yaml([string]$value) { "'" + $value.Replace("'","''") + "'" }
$productCode = Read-MsiProperty 'ProductCode'
$upgradeCode = Read-MsiProperty 'UpgradeCode'
$productName = Read-MsiProperty 'ProductName'
$publisher = Read-MsiProperty 'Manufacturer'
$actual = Read-MsiProperty 'ProductVersion'
if ($actual -ne $display) { throw "MSI version mismatch: expected $display, found $actual" }
if ([guid]$upgradeCode -ne [guid]'b5cba8f3-1756-4f0e-93cb-5b242b771da1') { throw 'Unexpected UpgradeCode.' }
$dir = Join-Path $root "desktopApp/build/m4rs-windows/winget/manifests/m/m4rshal/SimpMusic/$version"
New-Item -ItemType Directory -Force $dir | Out-Null
$schema = '1.28.0'
$common = "PackageIdentifier: $id`nPackageVersion: $version"
$utf8 = New-Object System.Text.UTF8Encoding($false)
function Write-Manifest([string]$suffix,[string]$type,[string]$body) {
    $schemaUrl = "https://aka.ms/winget-manifest.$type.$schema.schema.json"
    $header = "# yaml-language-server: `$schema=$schemaUrl`n"
    [IO.File]::WriteAllText((Join-Path $dir "$id$suffix.yaml"),$header + $body + "`n",$utf8)
}
Write-Manifest '' 'version' @"
$common
DefaultLocale: en-US
ManifestType: version
ManifestVersion: $schema
"@
Write-Manifest '.installer' 'installer' @"
$common
Installers:
- Architecture: x64
  InstallerType: msi
  Scope: user
  UpgradeBehavior: install
  InstallerUrl: $(Quote-Yaml $url)
  InstallerSha256: $hash
  ProductCode: $(Quote-Yaml $productCode)
  AppsAndFeaturesEntries:
  - DisplayName: $(Quote-Yaml $productName)
    Publisher: $(Quote-Yaml $publisher)
    DisplayVersion: $(Quote-Yaml $actual)
    ProductCode: $(Quote-Yaml $productCode)
    UpgradeCode: $(Quote-Yaml $upgradeCode)
ManifestType: installer
ManifestVersion: $schema
"@
Write-Manifest '.locale.en-US' 'defaultLocale' @"
$common
PackageLocale: en-US
Publisher: m4rshal
PublisherUrl: $repo
PackageName: SimpMusic Windows Fork
PackageUrl: $repo
License: GPL-3.0
LicenseUrl: $repo/blob/$tagUrl/LICENSE
ReleaseNotesUrl: $(Quote-Yaml "$repo/releases/tag/$tagUrl")
ShortDescription: Windows fork of SimpMusic with desktop playback controls and Stream Deck companion support.
Tags:
- music
- player
- windows
ManifestType: defaultLocale
ManifestVersion: $schema
"@
Write-Host "WinGet manifests: $dir"
Write-Host "Version: $version; MSI ProductVersion: $actual"
Write-Host "InstallerType: msi; Scope: user"
Write-Host "ProductCode: $productCode; UpgradeCode: $upgradeCode"
Write-Host "Installer URL: $url"
Write-Host "SHA256: $hash"
Write-Host "Validate: winget validate --manifest `"$dir`""
Write-Host 'Installer URL is prospective until the matching GitHub Release asset is published.'
