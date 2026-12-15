# MEKOTEK CAD AUTOMATION — SolidWorks 2025 Add-In kurulumu

MEKOTEK, SolidWorks içinde ayrı bir EXE başlatmadan çalışan resmi **COM Add-In** olarak yüklenir. Eklenti `SLDWORKS.exe` içinden SolidWorks'ün verdiği host uygulama nesnesini kullanır; ikinci bir SolidWorks süreci başlatmaz ve DLL injection kullanmaz.

## Hata düzeltmeleri

Kullanıcının gördüğü iki COM hatasının kaynağı farklıydı:

- **`0x8002802B (TYPE_E_ELEMENTNOTFOUND)`**: Eski bağlantı yolunda `RevisionNumber` geç bağlanmış `dynamic/IDispatch` ile çağrılıyordu. Bazı SolidWorks kurulumlarında type-library isim çözümleme başarısız olabiliyor. Uygulama ve Add-In artık SolidWorks 2025 PIA **33.0.0** içindeki `ISldWorks` arayüzünü erken bağlanmış (vtable) şekilde kullanıyor; `RevisionNumber`, doküman ve Add-In host çağrıları bu yoldan gider.
- **`0x800401E4 (MK_E_SYNTAX)`**: `SolidWorks_PID_<pid>` ROT display name değeri geçerli bir `BindToMoniker` girdisi değildi. Yedek bağlantı artık Running Object Table'ı listeler, tam display-name eşleşmesini bulur ve `IRunningObjectTable.GetObject` ile alır.

Add-In kullanımında bu ROT araması hiç gerekmez: `ConnectToSW` tarafından verilen SolidWorks host oturumu doğrudan kullanılır.

## Birleşik çevrimdışı paket

Windows CI ayrıca standalone uygulamayı, gerçek COM Add-In'i, kurulum betiklerini ve lisans/kaynak dosyalarını içeren `mekotek-cad-phase1-offline-windows-x64` ZIP artefaktını üretir. İlk kurulum adımları, .NET Framework/SolidWorks önkoşulları ve çevrimdışı çalışma sınırları için [OFFLINE-INSTALLATION.md](OFFLINE-INSTALLATION.md) kılavuzunu kullanın. Bu sayfadaki aşağıdaki adımlar, ayrı `mekotek-cad-phase1-addin` CI artefaktını doğrudan kurmak isteyenler içindir.

## Bilgisayara kurulum — hazır Add-In artefaktı

SolidWorks kullanacağınız bilgisayarda Visual Studio veya .NET SDK gerekmez. Windows x64 ve SolidWorks 2025 kurulu olmalıdır; .NET Framework 4.8 Runtime da bulunmalıdır (çoğu güncel Windows 10/11 kurulumunda zaten vardır).

1. SolidWorks 2025'i tamamen kapatın.
2. `mekotek-cad-phase1-addin` yayın paketini indirin ve ZIP'i **tamamını** boş bir klasöre çıkarın. Yalnızca `MEKOTEK.CAD.AddIn.dll` dosyasını kopyalamayın; paketle gelen bağımlılık DLL'leri de gerekir.
3. Çıkardığınız klasörde `Install-MEKOTEKAddIn.cmd` dosyasına sağ tıklayıp **Yönetici olarak çalıştır** deyin ve UAC onayını verin. Kurulum dosyaları `%ProgramFiles%\MEKOTEK\CAD Add-In` klasörüne kopyalanır ve 64-bit .NET `RegAsm` ile kaydedilir.
4. UAC yükseltmesini **aynı Windows kullanıcı hesabı** için onaylayın. Başka bir yönetici hesabının parolasını kullanırsanız başlangıç tercihi o hesaba yazılır.
5. SolidWorks 2025'i açın. **Araçlar > Eklentiler (Tools > Add-Ins)** penceresinde **MEKOTEK CAD AUTOMATION** öğesini bulun.
6. **Etkin Eklentiler (Active Add-Ins)** ve **Başlangıç (Start Up)** kutularının ikisini de işaretleyin. Kurulum ilk kez başlangıç değerini etkinleştirir; daha önce kullanıcı tarafından kapatılmış bir tercihi bilerek ezmez.
7. SolidWorks CommandManager'daki **MEKOTEK** düğmesini kullanın. Görünmezse üst menüdeki **MEKOTEK** yedek menüsünü açıp **MEKOTEK Paneli** komutunu çalıştırın.

Sonraki SolidWorks açılışlarında **Başlangıç** kutusu seçiliyse eklenti otomatik yüklenir. Panel, Task Pane içinde açılır. Ayrı `MEKOTEK.CAD.UI.exe` uygulamasını başlatıp bağlantı düğmesine basmanız gerekmez.

## Kaynak koddan publish ve kurulum

Geliştirme bilgisayarında Windows x64, Visual Studio 2022, **.NET desktop development** iş yükü ve .NET Framework 4.8 targeting pack gerekir. SolidWorks'ün kurulu olması yalnızca gerçek host testleri için gereklidir; derleme, NuGet'ten sabitlenmiş PIA 33.0.0 ile yapılır.

```powershell
cd src
dotnet restore .\MekotekCAD.sln
dotnet publish .\MEKOTEK.CAD.AddIn\MEKOTEK.CAD.AddIn.csproj `
  -c Release `
  --no-restore `
  -o .\artifacts\addin
Copy-Item .\tools\Install-MEKOTEKAddIn.cmd, `
          .\tools\Register-MEKOTEKAddIn.ps1, `
          .\tools\Uninstall-MEKOTEKAddIn.cmd, `
          .\tools\Unregister-MEKOTEKAddIn.ps1 `
          .\artifacts\addin\
```

Publish klasöründeki **tüm DLL'leri** ve dört kurulum dosyasını birlikte saklayın/dağıtın. `Install-MEKOTEKAddIn.cmd`, `src\tools` altından çalıştırıldığında önce `src\artifacts\addin`, sonra Release build klasörünü arar. Hazır yayın paketinin içinden çalıştırıldığında aynı klasördeki DLL'leri kullanır.

Komut satırından alternatif kayıt:

```powershell
# Yönetici PowerShell; SolidWorks kapalı olmalı.
.\src\tools\Register-MEKOTEKAddIn.ps1 -AddInPath .\src\artifacts\addin
```

Betik makine genelinde kayıt için yükseltilmiş yetki ister. Çalışma dosyalarını sabit `Program Files` klasörüne kopyalar; `regasm /codebase` bu sabit konuma kaydedilir, böylece proje/build klasörü taşınınca Add-In yolu bozulmaz.

## Oluşturulan kayıtlar

```text
HKLM\SOFTWARE\SolidWorks\AddIns\{93133D25-4E79-4500-8444-0FCA5BA51CD1}
HKCU\Software\SolidWorks\AddInsStartup\{93133D25-4E79-4500-8444-0FCA5BA51CD1}
```

```text
CLSID:  93133D25-4E79-4500-8444-0FCA5BA51CD1
ProgID: MEKOTEK.CAD.AddIn
```

Kayıt için 64-bit `C:\Windows\Microsoft.NET\Framework64\v4.0.30319\regasm.exe` kullanılır. SolidWorks 2025 x64 olduğundan 32-bit `Framework\regasm.exe` kullanılmamalıdır.

## SolidWorks içinde kullanım

- **MEKOTEK Paneli**: Task Pane'i açar.
- **Aktif Dokümanı Oku**: etkin dokümanın başlık, tür, dosya yolu ve konfigürasyon bilgisini gösterir.
- Panel mevcut SolidWorks oturumunu kullanır; yeni oturum başlatmaz.
- Panel veya Add-In kapanırken açık dokümanlar kapatılmaz, SolidWorks ana uygulama COM nesnesi serbest bırakılmaz.

## Sorun giderme

### Add-In listede görünmüyor

- `Install-MEKOTEKAddIn.cmd` işleminin yönetici yetkisiyle başarılı bittiğini doğrulayın.
- SolidWorks'ü kapatıp yeniden açın.
- Windows Kayıt Defteri'nde yukarıdaki HKLM anahtarının 64-bit görünümde bulunduğunu kontrol edin.
- .NET Framework 4.8 Runtime'ın kurulu olduğundan emin olun.

### Listede görünüyor ama açılmıyor veya Task Pane yok

Günlük dosyasını kontrol edin:

```text
%LOCALAPPDATA%\MEKOTEK\AddIn\mekotek-addin.log
```

Günlükte `ConnectToSW başarısız` varsa en son hata/HRESULT'ı, Windows sürümünü ve SolidWorks 2025 Service Pack numarasını not edin. Add-In'in yalnızca SolidWorks 2025 / `RevisionNumber 33.x` için hedeflendiğini unutmayın. Task Pane görünmezse **MEKOTEK Paneli** komutunu ve üst menüdeki yedek **MEKOTEK** menüsünü deneyin.

Standalone bağlantı düğmesi hâlâ kullanılıyorsa uygulama da artık erken bağlı PIA ile `RevisionNumber` ve SolidWorks API çağrılarını yapar. Gerçek entegrasyon için önerilen yol, Add-In'i SolidWorks içinden yüklemektir; Add-In, standalone uygulamanın `GetActiveObject`/ROT keşfine bağlı değildir.

### Başlangıçta yüklenmiyor

**Araçlar > Eklentiler** penceresindeki **Başlangıç** sütununu işaretleyin. Güncelleme/kurulum, kullanıcının önceden kaydettiği devre dışı tercihi değiştirmez.

## Kaldırma

1. SolidWorks 2025'i tamamen kapatın.
2. Başlangıçta çıkardığınız paket klasöründeki `Uninstall-MEKOTEKAddIn.cmd` dosyasına sağ tıklayıp **Yönetici olarak çalıştır** deyin. Aynı Windows hesabını kullanın.
3. Betik 64-bit COM kaydını kaldırır ve `%ProgramFiles%\MEKOTEK\CAD Add-In` kurulum klasörünü siler.

PowerShell ile:

```powershell
# Yönetici PowerShell; SolidWorks kapalı olmalı.
.\src\tools\Unregister-MEKOTEKAddIn.ps1
```

## Doğrulama sınırı

Derleme, birim testleri ve 64-bit COM kayıt/kaldırma otomasyonu Windows CI'da çalışır. CI, kullanıcının bilgisayarındaki SolidWorks oturumunu başlatamaz; gerçek yükleme, callback, Task Pane ve tekrarlı etkinleştir/kapat testleri için [SOLIDWORKS-2025-VALIDATION.md](SOLIDWORKS-2025-VALIDATION.md) Tests 7–8 çalıştırılmalıdır. Bu ortamdan kullanıcının bilgisayarına doğrudan yazılım kuramam; yukarıdaki imzalı/yönetici onaylı yerel adımlar kurulumu tamamlar.
