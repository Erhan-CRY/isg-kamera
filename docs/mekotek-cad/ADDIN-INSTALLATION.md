# MEKOTEK SolidWorks 2025 Add-In Kurulum ve Kullanım Kılavuzu

Bu modül, ayrı bir programın SolidWorks'e “enjekte” edilmesi değil; SolidWorks'ün resmi **COM Add-In** mekanizmasıyla aynı süreç içinde yüklenen bir eklentidir. `SLDWORKS.exe` sürecine doğrudan DLL injection veya kanca yapılmaz.

## Sağlanan entegrasyon

- `ISwAddin` COM sözleşmesi (`ConnectToSW` / `DisconnectFromSW`)
- SolidWorks 2025 `RevisionNumber 33.x` doğrulaması
- `SetAddinCallbackInfo2` ile komut callback kaydı
- CommandManager menü/toolbar grubu
- CommandGroup çalışmazsa yedek üst menü
- SolidWorks Task Pane içinde WPF paneli (`DisplayWindowFromHandlex64` erken bağlanmış COM arayüzüyle)
- Ortak `MEKOTEK.CAD.SolidWorks` hizmeti ve STA COM kuyruğu
- Host tarafından sağlanan oturumu koruma; yeni SolidWorks penceresi başlatmama
- Kapatılırken menü, Task Pane, WPF kontrolü ve COM referanslarının temizlenmesi
- Yerel tanılama günlüğü

## Derleme

Windows 10/11 x64, Visual Studio 2022, .NET Framework 4.8 targeting pack ve .NET desktop development iş yükü gerekir. SolidWorks PIAs derleme için zorunlu değildir.

```powershell
cd src
dotnet restore MekotekCAD.sln
dotnet build MekotekCAD.sln -c Release --no-restore
dotnet publish .\MEKOTEK.CAD.AddIn\MEKOTEK.CAD.AddIn.csproj -c Release --no-restore -o .\artifacts\addin
```

Çıktı klasöründeki bütün DLL'leri birlikte dağıtın. Yalnızca `MEKOTEK.CAD.AddIn.dll` dosyasını kopyalamak yeterli değildir.

## Kayıt (kurulum)

1. SolidWorks 2025'i kapatın.
2. `src\tools\Install-MEKOTEKAddIn.cmd` dosyasını çalıştırın ve yönetici onayını verin.
3. Betik `Framework64\v4.0.30319\regasm.exe /codebase` çağrısını yapar ve SolidWorks registry kayıtlarını oluşturur.
4. SolidWorks 2025'i açın.
5. **Araçlar > Eklentiler** bölümünde **MEKOTEK CAD AUTOMATION** kaydını görün ve etkinleştirin.

Komut satırından elle kayıt:

```powershell
$dll = "C:\Path\To\MEKOTEK.CAD.AddIn.dll"
C:\Windows\Microsoft.NET\Framework64\v4.0.30319\regasm.exe /codebase $dll
```

HKLM kaydı eklentiyi Add-In Manager'da listeler; HKCU Startup değeri yalnızca mevcut değilse `1` yapılır. Böylece yeniden kurulum, kullanıcının Add-In Manager'da verdiği devre dışı bırakma tercihini ezmez.

Kayıt sırasında oluşturulan anahtarlar:

```text
HKLM\SOFTWARE\SolidWorks\AddIns\{93133D25-4E79-4500-8444-0FCA5BA51CD1}
HKCU\Software\SolidWorks\AddInsStartup\{93133D25-4E79-4500-8444-0FCA5BA51CD1}
```

CLSID ve ProgID sürümler arasında değiştirilmemelidir:

```text
CLSID:  93133D25-4E79-4500-8444-0FCA5BA51CD1
ProgID: MEKOTEK.CAD.AddIn
```

## SolidWorks içinde kullanım

- **CommandManager** içinde MEKOTEK grubünü kullanabilirsiniz.
- **MEKOTEK Paneli** komutu Task Pane'i açar.
- Task Pane açıldığında mevcut SolidWorks 2025 oturumuna otomatik bağlanır.
- **Aktif Dokümanı Oku** gerçek doküman başlığını, türünü, yolunu ve aktif konfigürasyonu gösterir.
- Panel kapatılsa bile SolidWorks oturumu kapanmaz.

## Kaldırma

1. SolidWorks 2025'i kapatın.
2. `src\tools\Uninstall-MEKOTEKAddIn.cmd` dosyasını yönetici olarak çalıştırın.

Elle kaldırma:

```powershell
C:\Windows\Microsoft.NET\Framework64\v4.0.30319\regasm.exe /unregister "C:\Path\To\MEKOTEK.CAD.AddIn.dll"
```

## Tanılama

Add-In günlüğü:

```text
%LOCALAPPDATA%\MEKOTEK\AddIn\mekotek-addin.log
```

Sık karşılaşılan nedenler:

- **Eklenti listede yok:** DLL `regasm /codebase` ile kaydedilmemiş veya HKLM anahtarları oluşmamış.
- **Eklenti yükleniyor ama kapanıyor:** .NET Framework 4.8 eksik, bağımlı DLL'ler eksik veya günlükte `ConnectToSW` hatası var.
- **Task Pane görünmüyor:** CommandGroup yedeği çalışıyor olabilir; üst menüdeki **MEKOTEK** menüsünü kontrol edin.
- **COM erişim hatası:** SolidWorks ve kayıt işlemi aynı kullanıcı/yönetici düzeyinde olmalıdır.
- **Yanlış sürüm:** Bu sürüm yalnızca SolidWorks 2025 / RevisionNumber 33.x içindir.

## Doğrulama durumu

Add-In kaynağı, COM görünürlüğü, registry kayıtları, Task Pane ve temizlik kodu Windows CI'da derlenmiş, birim testlerden geçmiş, gerçek 64-bit `regasm` ile kayıt/kaldırma doğrulanmış ve `mekotek-cad-phase1-addin` artefaktı olarak publish edilmiştir. Bu geliştirme ortamında SolidWorks kurulu olmadığı için **gerçek SolidWorks 2025 içinde yükleme, callback, Task Pane ve kapatma testi kullanıcı makinesinde yapılmalıdır**. Gerçek test tamamlanmadan Add-In üretimde doğrulanmış sayılmaz.
