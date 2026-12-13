# MEKOTEK CAD AUTOMATION

SolidWorks 2025 için .NET Framework 4.8 / WPF tabanlı CAD ve üretim otomasyonu.

## Bu depodaki konum

Yeni çözüm, mevcut İSG Kamera uygulamasının dosyalarını değiştirmeden `src/` altında geliştirilmektedir:

```text
src/MekotekCAD.sln
src/MEKOTEK.CAD.UI/
src/MEKOTEK.CAD.Core/
src/MEKOTEK.CAD.SolidWorks/
src/MEKOTEK.CAD.Drawing/
src/MEKOTEK.CAD.SheetMetal/
src/MEKOTEK.CAD.Export/
src/MEKOTEK.CAD.Assembly/
src/MEKOTEK.CAD.Reporting/
src/MEKOTEK.CAD.Database/
src/MEKOTEK.CAD.AddIn/
src/MEKOTEK.CAD.Tests/
```

## Geliştirme durumu

| Aşama | Konu | Durum |
|---|---|---|
| 1 | Proje iskeleti ve SolidWorks 2025 bağlantısı | Kod ve Windows derlemesi tamam; gerçek SolidWorks oturum testi bekliyor |
| 2 | SLDPRT / SLDASM analiz motoru | Planlandı |
| 3 | Sheet Metal ve gerçek Flat Pattern DXF/DWG | Planlandı |
| 4 | Otomatik teknik resim | Planlandı |
| 5 | PDF, DWG, STEP ve Excel | Planlandı |
| 6 | Montaj ve BOM | Planlandı |
| 7 | Standalone / COM Add-in entegrasyonu ve toplu işlem | COM Add-in derlendi ve publish edildi; gerçek SolidWorks testi ve toplu işlem bekliyor |
| 8 | Kalite kontrol ve testler | Planlandı |
| 9 | MSI ve kullanıcı kılavuzu | Planlandı |

**Aşama 1'de DXF, DWG, PDF, STEP veya Excel BOM üretimi yapılmaz.** Bu özelliklerin arayüzdeki karşılığı henüz yoktur ve tamamlanmış gibi gösterilmez.

## Öncelikli üretim özellikleri

1. **Sheet Metal → DXF/DWG:** SolidWorks'ün gerçek Flat Pattern geometrisi ve `IExportToDWG2` çıktısı. Aşama 3.
2. **SolidWorks → PDF/DWG:** Otomatik teknik resim. Aşama 4–5.
3. **Montaj → Excel BOM:** Alt montaj çarpanları ve üretim listeleri. Aşama 6.

## Derleme

Gereksinimler:

- Windows 10/11 x64
- Visual Studio 2022
- **.NET desktop development** iş yükü
- .NET Framework 4.8 targeting pack
- SolidWorks 2025 yalnızca gerçek COM entegrasyon testleri için gereklidir; derleme NuGet'ten 2025 PIA 33.0.0 paketini geri yükler, makinede SolidWorks kurulu olmasını gerektirmez.

```powershell
cd src
dotnet restore MekotekCAD.sln
dotnet build MekotekCAD.sln -c Release --no-restore
```

Standalone çalıştırma:

```powershell
.\MEKOTEK.CAD.UI\bin\Release\net48\MEKOTEK.CAD.UI.exe
```

Çözüm `AnyCPU` ve `Prefer32Bit=false` olarak ayarlanmıştır. SolidWorks 2025 x64 bir süreçtir; eklentiyi zorla x86 derlemek, host süreçle COM uyumsuzluğu yaratabilir.

## Test

SolidWorks gerektirmeyen birim testleri:

```powershell
dotnet test .\MEKOTEK.CAD.Tests\MEKOTEK.CAD.Tests.csproj `
  -c Release `
  --filter "Category!=SolidWorksIntegration"
```

Gerçek SolidWorks 2025 bağlantı testi:

```powershell
# Önce SolidWorks 2025'i normal kullanıcı hesabıyla açın.
$env:MEKOTEK_SOLIDWORKS_INTEGRATION = "1"
$env:MEKOTEK_SOLIDWORKS_ALLOW_START = "0"
dotnet test .\MEKOTEK.CAD.Tests\MEKOTEK.CAD.Tests.csproj `
  -c Release `
  --filter "Category=SolidWorksIntegration"
```

Etkin oturum yoksa testin yeni bir SolidWorks 2025 oturumu başlatmasına izin vermek için `MEKOTEK_SOLIDWORKS_ALLOW_START=1` yapılır. Test, bağlantı sonunda oturumu kapatmaz; yalnızca kendi COM referansını serbest bırakır.

## SolidWorks içi Add-In

`MEKOTEK.CAD.AddIn` projesi, SolidWorks 2025 içinde ayrı bir EXE açmadan çalışan resmi COM Add-In'dir:

- `ISwAddin.ConnectToSW` / `DisconnectFromSW`
- SolidWorks 2025 PIA 33.0.0 ile erken bağlanmış `ISldWorks`/doküman çağrıları; `0x8002802B` late-binding yolunu kullanmaz
- CommandManager menüsü ve yedek üst menü
- SolidWorks Task Pane içinde WPF paneli
- SolidWorks'ün verdiği host oturumunu kullanma ve host COM nesnesini güvenli biçimde koruma
- Publish artefaktına eklenen `Install-MEKOTEKAddIn.cmd` / `Uninstall-MEKOTEKAddIn.cmd` betikleri

Kurulum, kayıt, kaldırma ve tanılama adımları: [ADDIN-INSTALLATION.md](ADDIN-INSTALLATION.md)

## Mimari

Ayrıntılar: [ARCHITECTURE.md](ARCHITECTURE.md)

Gerçek SolidWorks doğrulama adımları: [SOLIDWORKS-2025-VALIDATION.md](SOLIDWORKS-2025-VALIDATION.md)

Aşama sonuçları: [PHASE-1-REPORT.md](PHASE-1-REPORT.md)
