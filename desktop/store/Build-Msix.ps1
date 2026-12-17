#requires -Version 7.2
[CmdletBinding(DefaultParameterSetName='Preview')]
param(
    [Parameter(ParameterSetName='Preview')][switch]$Preview,
    [Parameter(Mandatory, ParameterSetName='Store')][ValidateNotNullOrEmpty()][string]$IdentityName,
    [Parameter(Mandatory, ParameterSetName='Store')][ValidateNotNullOrEmpty()][string]$Publisher,
    [Parameter(Mandatory, ParameterSetName='Store')][ValidateNotNullOrEmpty()][string]$PublisherDisplayName,
    [Parameter(Mandatory, ParameterSetName='Store')][ValidateNotNullOrEmpty()][string]$DisplayName,
    [string]$SdkDirectory,
    [string]$OutputDirectory = "$PSScriptRoot\..\build\store",
    [string]$WorkDirectory = "$PSScriptRoot\..\build\msix"
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'Build on Windows x64 with the Windows desktop distribution.' }
$desktop = (Resolve-Path "$PSScriptRoot\..").Path
$game = (Resolve-Path "$desktop\build\compose\binaries\main\app\Muzayede").Path
$state = ([xml](Get-Content "$game\app\.jpackage.xml" -Raw)).'jpackage-state'
$version = $state.'app-version'
$declared = (Select-String -Path "$desktop\build.gradle" -Pattern "packageVersion\s*=\s*'([^']+)'").Matches.Groups[1].Value
if ($state.platform -ne 'windows' -or $version -ne $declared -or $version -notmatch '^\d+\.\d+\.\d+$') {
    throw 'Missing or outdated Windows app image. Run gradlew.bat :desktop:createDistributable first.'
}
foreach ($binary in 'Muzayede.exe','runtime\bin\server\jvm.dll','runtime\bin\java.dll') {
    $reader = [IO.BinaryReader]::new([IO.File]::OpenRead("$game\$binary"))
    try {
        $reader.BaseStream.Position = 60
        $reader.BaseStream.Position = $reader.ReadInt32()
        if ($reader.ReadUInt32() -ne 0x4550 -or $reader.ReadUInt16() -ne 0x8664) {
            throw "Expected an x64 Windows binary at $binary"
        }
    } finally { $reader.Dispose() }
}
$jar = Get-ChildItem "$game\app\desktop-*.jar" | Where-Object Name -Match '^desktop-[a-f0-9]+\.jar$'
$archive = [IO.Compression.ZipFile]::OpenRead($jar.FullName)
try {
    foreach ($entry in 'assets/categories.json','assets/categories_en.json','assets/judge.bin',
                       'raw/music.wav','raw/gavel.wav','raw/victory.wav','tr/muzayede/desktop/MainKt.class') {
        if (!$archive.GetEntry($entry).Length) { throw "Missing game resource $entry" }
    }
} finally { $archive.Dispose() }

$work = (New-Item -ItemType Directory -Path (Join-Path $WorkDirectory ([IO.Path]::GetRandomFileName()))).FullName
$out = (New-Item -ItemType Directory -Path $OutputDirectory -Force).FullName
if (!$SdkDirectory) {
    # Pin the full SDK archive digest before extracting any executables.
    $sdk = '10.0.26100.9457'
    $url = "https://api.nuget.org/v3-flatcontainer/microsoft.windows.sdk.buildtools/$sdk/microsoft.windows.sdk.buildtools.$sdk.nupkg"
    $expected = '4C2E0D85F3490E7F7C065C35B4C47FE913B1BC9627E9711AE349B2CDC7EDC791'
    $tools = "$WorkDirectory\BuildTools.$sdk.nupkg"
    if (!(Test-Path -LiteralPath $tools)) { Invoke-WebRequest -Uri $url -OutFile $tools }
    if ((Get-FileHash -LiteralPath $tools).Hash -ne $expected) { throw 'Unexpected Windows SDK checksum.' }
    $SdkDirectory = (New-Item -ItemType Directory -Path "$work\SDK").FullName
    $archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $tools).Path)
    try {
        foreach ($file in $archive.Entries) {
            if ($file.FullName -notlike 'bin/10.0.26100.0/x64/*') { continue }
            if ($file.Name -match '^(makeappx\.exe|makepri\.exe|appxpackaging\.dll|appxsip\.dll|opcservices\.dll|mrmsupport\.dll|Microsoft\.Windows\.Build.*\.manifest)$') {
                [IO.Compression.ZipFileExtensions]::ExtractToFile($file,"$SdkDirectory\$($file.Name)")
            }
        }
    } finally { $archive.Dispose() }
}
$SdkDirectory = (Resolve-Path -LiteralPath $SdkDirectory).Path
function Invoke-PackagingTool([string]$tool, [string[]]$arguments) {
    $messages = & "$SdkDirectory\$tool.exe" @arguments 2>&1
    if ($LASTEXITCODE -ne 0) { throw (($messages | Out-String).Replace([string][char]0,'')) }
}

# Keep the SDK resource index separate from the unmodified jpackage image.
$root = (New-Item -ItemType Directory -Path "$work\layout").FullName
$manifest = [xml](Get-Content "$PSScriptRoot\AppxManifest.xml" -Raw)
$package = $manifest.Package
$package.Identity.Version = "$version.0"
if ($PSCmdlet.ParameterSetName -eq 'Store') {
    if ($IdentityName -eq $package.Identity.Name -or $Publisher -eq $package.Identity.Publisher) {
        throw 'Supply your actual Partner Center identity.'
    }
    $package.Identity.Name = $IdentityName
    $package.Identity.Publisher = $Publisher
    $package.Properties.PublisherDisplayName = $PublisherDisplayName
    $package.Properties.DisplayName = $DisplayName
    $package.Applications.Application.VisualElements.DisplayName = $DisplayName
    $suffix = 'store'
} else {
    $suffix = 'preview'
}
$manifest.Save("$root\AppxManifest.xml")
$descriptions = @{
    'en-US' = 'A two-player auction game on one screen.'
    'tr-TR' = 'Tek ekranda iki kişilik açık artırma oyunu.'
}
foreach ($lang in $descriptions.Keys) {
    $path = New-Item -ItemType Directory -Path "$root\Strings\$lang"
    $resource = [xml]'<root><data name="Description"><value/></data></root>'
    $resource.root.data.value = $descriptions[$lang]
    $resource.Save("$($path.FullName)\Resources.resw")
}

Add-Type -AssemblyName System.Drawing
$assets = New-Item -ItemType Directory -Path "$root\Assets"
$icon = [Drawing.Image]::FromFile((Resolve-Path "$desktop\..\web\icon-512.png").Path)
function Export-Logo([string]$name, [int]$size) {
    $bitmap = [Drawing.Bitmap]::new($size,$size)
    $graphics = [Drawing.Graphics]::FromImage($bitmap)
    try {
        $graphics.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $graphics.PixelOffsetMode = [Drawing.Drawing2D.PixelOffsetMode]::HighQuality
        $graphics.DrawImage($icon,0,0,$size,$size)
        $bitmap.Save("$($assets.FullName)\$name.png",[Drawing.Imaging.ImageFormat]::Png)
    } finally { $graphics.Dispose(); $bitmap.Dispose() }
}
try {
    $logos = @{ StoreLogo=50; Square44x44Logo=44; Square150x150Logo=150 }
    foreach ($key in $logos.Keys) {
        Export-Logo $key $logos[$key]
        foreach ($scale in 125,150,200,400) {
            $size = [int][Math]::Ceiling($logos[$key]*$scale/100.0)
            if ($size -le $icon.Width) { Export-Logo "$key.scale-$scale" $size }
        }
    }
    foreach ($size in 16,20,24,32,40,44,48,64,96,256) {
        Export-Logo "Square44x44Logo.targetsize-$($size)_altform-unplated" $size
    }
} finally { $icon.Dispose() }

$config = "$work\pri.xml"
Invoke-PackagingTool MakePri @('createconfig','/cf',$config,'/dq','en-US','/pv','10.0.0')
$pri = [xml](Get-Content $config -Raw)
# All languages and scales belong in this one package.
$null = $pri.resources.RemoveChild($pri.resources.packaging)
$pri.Save($config)
Invoke-PackagingTool MakePri @('new','/pr',$root,'/cf',$config,'/mn',"$root\AppxManifest.xml",'/of',"$root\resources.pri")
Invoke-PackagingTool MakePri @('dump','/if',"$root\resources.pri",'/of',"$work\index.xml",'/dt','detailed')
$index = Get-Content "$work\index.xml" -Raw
foreach ($text in $descriptions.Values) {
    if (!$index.Contains($text)) { throw "Missing localized resource: $text" }
}

$files = [ordered]@{}
foreach ($file in (Get-ChildItem $root -File -Recurse -Exclude '*.resw' | Sort-Object FullName)) {
    $files[$file.FullName.Substring($root.Length+1)] = $file.FullName
}
foreach ($file in (Get-ChildItem $game -File -Force -Recurse | Sort-Object FullName)) {
    $files['Game\' + $file.FullName.Substring($game.Length+1)] = $file.FullName
}
$mapping = @('[Files]') + @($files.Keys | ForEach-Object { '"{0}" "{1}"' -f $files[$_],$_ })
Set-Content "$work\files.txt" -Value $mapping -Encoding utf8BOM
$filename = "Muzayede-$version-x64-$suffix-unsigned.msix"
Invoke-PackagingTool MakeAppx @('pack','/h','SHA256','/f',"$work\files.txt",'/p',"$work\$filename")
Invoke-PackagingTool MakeAppx @('unpack','/p',"$work\$filename",'/d',"$work\verify")
foreach ($relative in $files.Keys) {
    $actual = (Get-FileHash -LiteralPath "$work\verify\$relative").Hash
    if ($actual -ne (Get-FileHash -LiteralPath $files[$relative]).Hash) { throw "Package mismatch for $relative" }
}
$artifact = Copy-Item -LiteralPath "$work\$filename" -Destination "$out\$filename" -PassThru
$hash = (Get-FileHash -LiteralPath $artifact.FullName).Hash.ToLowerInvariant()
Set-Content "$out\$filename.sha256" -Value "$hash  $filename" -Encoding ascii
Write-Output "Verified $($files.Count) files. SHA-256 $hash"
Write-Output $artifact.FullName
