# Aşama 1 Raporu — Proje İskeleti ve SolidWorks 2025 Bağlantısı

## Teslim edilen çalışan kod

- 11 projelilik Visual Studio 2022 çözümü.
- .NET Framework 4.8, WPF, `AnyCPU`, `Prefer32Bit=false`.
- `SldWorks.Application.33`, genel `SldWorks.Application` ve `SolidWorks_PID_*` ROT moniker'larını sırayla deneyen bağlantı fabrikası.
- Doğrudan `CLSIDFromProgID` + `GetActiveObject` COM köprüsü ve `SolidWorks_PID_<pid>` adları için ROT enumerasyonu.
- SolidWorks 2025 PIA 33.0.0 ile erken bağlanmış `ISldWorks`/doküman çağrıları; `RevisionNumber()` için late-bound type-library çözümlemesi yok.
- Her standalone adayı için `RevisionNumber()` ile 33.x sürüm doğrulaması; yanlış sürüm veya okunamayan adayın serbest bırakılması.
- Tek STA thread, sıralı iş kuyruğu ve Windows mesaj pompası.
- Mevcut oturumu koruyan, yalnızca kendi oturumunu yapılandırabilen yaşam döngüsü.
- COM ara nesneleri ve uygulama referansının kontrollü serbest bırakılması.
- Salt okunur ve sessiz `OpenDoc6` çağrısı; hata/uyarı maskeleri sonuca taşınır.
- Aktif doküman başlığı, yolu, türü ve konfigürasyon okuma.
- Gerçek sonuçları gösteren WPF bağlantı ekranı.
- SolidWorks içinde çalışan COM Add-In, CommandGroup/yedek menü ve WPF Task Pane.
- Host tarafından sağlanan oturumu ödünç alan ve yalnızca kendi referansını serbest bırakan yaşam döngüsü.
- SQLite sağlayıcısı içeren veritabanı proje iskeleti.
- Birim testleri ve gerçek SolidWorks entegrasyon testi.

## Doğrulama

### Yerel statik kontrol

```text
python3 src/tools/validate_architecture.py
```

Sonuç: **BAŞARILI — 111 kontrol geçti.**

Kontroller; 11 projenin varlığını, `net48`, `AnyCPU`, `Prefer32Bit=false`, WPF ayarlarını, döngüsüz proje bağımlılıklarını ve SolidWorks 2025/STA çekirdek dosyalarını doğrular.

### Windows derlemesi ve birim testleri

GitHub Actions `windows-2022` işçisinde şu işlemler çalıştırıldı:

1. Mimari doğrulama
2. NuGet restore
3. Release çözüm derlemesi
4. SolidWorks gerektirmeyen birim testleri
5. WPF standalone publish
6. SolidWorks COM Add-In publish
7. 64-bit `regasm /codebase` kaydı, SolidWorks registry doğrulaması ve `/unregister` temizliği

Sonuç: **BAŞARILI**

- Tarih: 2026-12-08
- Add-In doğrulama commit'i: `bc40a7e560806658f597adb7ca2e27b7793a7c14`
- CI: <https://github.com/Erhan-CRY/isg-kamera/actions/runs/48242777246>
- Çalışan birim testi: **47** (43 önceki test + 2 Add-In kimliği testi + 2 COM sözleşme testi)
- Standalone EXE artefaktı: `mekotek-cad-phase1-standalone` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48242777246/artifacts/16255405677>)
- Add-In artefaktı: `mekotek-cad-phase1-addin` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48242777246/artifacts/16254901752>)
- Test sonuçları: `mekotek-cad-phase1-test-results` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48242777246/artifacts/16254243961>)

Derleme sırasında bulunan ve düzeltilen net48 uyumluluk sorunları:

- `IsExternalInit` gerektiren `init` erişimcileri → `set`
- SolidWorks 2025 PIA 33.0.0 ile erken bağlanmış COM çağrıları ve publish bağımlılıkları
- Void STA işlemleri için `Action` aşırı yüklemesi
- WPF `Cursors` namespace'i
- xUnit 2.9.2 ile uyumlu, ortam değişkenine göre keşfedilen entegrasyon testi
- Task Pane `DisplayWindowFromHandlex64` çağrısı için erken bağlanmış `ITaskpaneView` COM projeksiyonu
- `ElementHost` için geçersiz WPF `Window` argümanı isteyen klavye interop çağrısının kaldırılması

### Çevrimdışı kurulum paketi

Windows workflow artık mevcut standalone WPF uygulamasını ve gerçek COM Add-In'i bir arada taşıyan `mekotek-cad-phase1-offline-windows-x64` indirilebilir artefaktını üretmek üzere yapılandırılmıştır. Actions indirme dosyasını ZIP olarak verir; bir kez çıkartınca kurulum dosyaları kök klasörde bulunur. Paketleme betiği gerekli içerikleri ve kaynak ağacını doğrular; `SHA256SUMS.txt` dosyası paket dosyalarının SHA-256 değerlerini içerir. `Source` klasörü ilgili kaynak ve lisans dosyalarını içerir.

- Standalone kurulum kullanıcı hesabına `%LOCALAPPDATA%\Programs\MEKOTEK\CAD Automation` altına yapılır; yönetici izni gerekmez. Tanınmayan mevcut klasörün üzerine yazmayı reddeder, mevcut MEKOTEK kurulumunu güncellemeden önce onay ister.
- Add-In hâlâ gerçek SolidWorks COM Add-In'dir; isteğe bağlı kurulum/kaldırma 64-bit RegAsm ile, yönetici izni ve SolidWorks kapalıyken yapılır.
- Paket Windows 10/11 x64 ve .NET Framework 4.8+ gerektirir. .NET runtime pakete gömülmez veya indirilmez; gerçek CAD bağlantısı için kullanıcının SolidWorks 2025 lisansı/kurulumu gerekir.
- Aşama 1 uygulama kodu yerel COM üzerinden çalışır; kurulum/başlangıç için ağ hizmeti kullanılmaz.
- Teslim biçimi MSI/Setup.exe değil, PowerShell betikli çevrimdışı ZIP'tir; kod imzalı değildir.

Sandbox Windows/.NET araçlarına sahip olmadığından bu değişiklik kapsamında ZIP'i yerelde üretmek veya gerçek kurulum testini çalıştırmak mümkün olmadı. Bu yeni Windows CI artefaktı yalnızca ilgili GitHub Actions çalışması başarılı olursa hazır sayılır. Gerçek SolidWorks 2025 içinde yükleme/COM callback kabul testi de ayrıca gereklidir.

### Kullanıcının bildirdiği COM hatalarının düzeltmesi

İlk yedek bağlantı yaklaşımı adayları deniyordu; ancak kullanıcının gerçek hata metni, `RevisionNumber` çağrısının kendisinin `TYPE_E_ELEMENTNOTFOUND (0x8002802B)` ile düştüğünü ve `Marshal.BindToMoniker("SolidWorks_PID_<pid>")` yolunun `MK_E_SYNTAX (0x800401E4)` verdiğini gösterdi. Bu nedenle yalnızca aday sırası değiştirilmedi:

1. `RevisionNumber` ve servis tarafından kullanılan uygulama/doküman metotları 2025 PIA 33.0.0 içindeki erken bağlanmış `ISldWorks`, `IModelDoc2` ve konfigürasyon arayüzleriyle çağrılıyor.
2. Add-In, ayrı oturum aramak yerine SolidWorks'ün `ConnectToSW` callback'inde verdiği `thisSw` nesnesini kullanıyor.
3. Standalone yedek araması PID moniker'ını `BindToMoniker`'a göndermiyor; ROT'u tarayıp eşleşen monikeri `GetObject` ile bağlıyor.
4. `ITaskpaneView.ShowView`, `HideView` ve `DeleteView` dönüş tipleri `void` olarak hizalandı.
5. Add-In host tarafından sahip olunan `ISldWorks` RCW'sini `FinalReleaseComObject` ile serbest bırakmıyor.

Bu kod düzeltmeleri statik kontrol ve Windows CI ile doğrulanmalıdır; gerçek makinede SolidWorks 2025 içinde yükleme, callback ve Task Pane davranışı ayrıca kabul testinden geçmelidir.

### SolidWorks içi COM Add-In çalışması

Kullanıcının istediği “SolidWorks içinde çalışan modül” yaklaşımı için `MEKOTEK.CAD.AddIn` projesi gerçek bir COM Add-In'e dönüştürüldü:

- Resmi `ISwAddin` IID'si (`DA306A0D-EAC5-4406-8610-B1DA805D9270`) ile `ConnectToSW` / `DisconnectFromSW`.
- Sabit CLSID/ProgID ve `ComRegisterFunction` / `ComUnregisterFunction`.
- `regasm /codebase` ile kurulum/kaldırma betikleri.
- CommandGroup ve başarısız olursa yedek menü.
- WPF Task Pane paneli ve ortak `SolidWorksService` kullanımı.
- Host oturumuna `AttachAsync` ile bağlanma; yeni SolidWorks penceresi başlatmama.
- Kapanışta UI, Task Pane, COM referansları ve STA hizmetinin temizlenmesi.
- Kullanıcının HKCU Startup tercihini koruyan, ilk kurulumda otomatik yükleme yapan registry kaydı.

Kurulum kılavuzu: `ADDIN-INSTALLATION.md`. Add-In kaynağı Windows CI'da derlenmiş, birim testlerden geçmiş ve ayrı artefakt olarak publish edilmiştir. Gerçek SolidWorks içi yükleme ve callback testi henüz yapılmadığından Add-In “üretimde doğrulandı” olarak raporlanmamıştır.

### Gerçek SolidWorks 2025 testi

Bu geliştirme ortamında Windows ve SolidWorks bulunmadığı için gerçek COM testi burada çalıştırılmamıştır. Gerçek makine adımları `SOLIDWORKS-2025-VALIDATION.md` içindedir. CI yalnızca derleme ve birim testlerini doğrular; SolidWorks lisansı/oturumu içermez.

**Bu nedenle Aşama 1'in kod ve derleme kısmı tamamlandı; gerçek SolidWorks 2025 oturum doğrulaması yapılmadan Aşama 1 kabul edilmiş sayılmayacak ve Aşama 2'ye geçilmeyecektir.**

## Bilinçli olarak tamamlanmamış özellikler

- Aşama 2 parça ve montaj analiz motoru
- Aşama 3 Flat Pattern DXF/DWG
- Aşama 4 teknik resim
- Aşama 5 PDF/STEP/Excel
- Aşama 6 BOM
- Aşama 7 toplu işlem ve gerçek SolidWorks içi Add-In kabul testi
- Aşama 8 üretim kalite kontrolü
- Aşama 9 MSI

Bu nedenle ilk sürüm henüz lazer kesim, teknik resim veya BOM üretimine onaylı değildir.
