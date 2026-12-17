# Müzayede for Windows x64

This folder builds an unsigned MSIX from the Compose Desktop app image. The package includes the Java runtime, game engine, offline judge, both catalogs, audio, localized Windows descriptions and icon variants. Windows 10 version 2004 or later is required.

## Local preview

Run these commands from the repository root in PowerShell 7.2 or newer on Windows x64 with JDK 17.

```powershell
.\gradlew.bat :desktop:createDistributable
.\desktop\store\Build-Msix.ps1 -Preview
```

The script verifies and caches the pinned [Microsoft Windows SDK BuildTools package](https://www.nuget.org/packages/Microsoft.Windows.SDK.BuildTools/10.0.26100.9457). For an offline build, pass `-SdkDirectory` with the local Windows SDK x64 folder containing MakePri and MakeAppx.

The output in `desktop/build/store/` includes an MSIX and its SHA-256 checksum. The preview identity is `LocalPreview.Muzayede`. Keep this package for inspection only. For normal installation, use the [Windows installer](https://github.com/influx34/muzayede/releases/latest).

## Partner Center package

Reserve the product name in Partner Center. Under Product identity, copy the exact Package/Identity/Name, Package/Identity/Publisher and Package/Properties/PublisherDisplayName. Supply the reserved product name as DisplayName. This command prompts for those four public values.

```powershell
$product = @{
    IdentityName = Read-Host 'Package/Identity/Name'
    Publisher = Read-Host 'Package/Identity/Publisher'
    PublisherDisplayName = Read-Host 'Package/Properties/PublisherDisplayName'
    DisplayName = Read-Host 'Reserved product name'
}
.\desktop\store\Build-Msix.ps1 @product
```

The `*-store-unsigned.msix` file uses the version in the desktop build with a zero fourth field. Increment the desktop version and rebuild the app image for updates. The package requests `runFullTrust` to launch the self-contained Java desktop game as a standard user. Microsoft reviews restricted capabilities and signs packages distributed through the Store.

## Verification

The script checks the x64 launcher and JVM binaries, verifies game resources, builds and inspects a bilingual PRI, then packs and unpacks the MSIX using the Windows SDK. It checks the SHA-256 of every unpacked file against the original before copying the package to the output directory. Temporary SDK, index and unpacked files stay under `desktop/build/msix/` by default.

The build performs no installation, certificate changes or submission. Test the signed app on Windows and complete Microsoft certification separately.

See [Microsoft’s desktop MSIX manifest guidance](https://learn.microsoft.com/en-us/windows/msix/desktop/desktop-to-uwp-manual-conversion) and [Store package requirements](https://learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msix/app-package-requirements).
