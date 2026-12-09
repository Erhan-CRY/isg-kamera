# Aşama 1 Raporu — Proje İskeleti ve SolidWorks 2025 Bağlantısı

## Teslim edilen çalışan kod

- 11 projelilik Visual Studio 2022 çözümü.
- .NET Framework 4.8, WPF, `AnyCPU`, `Prefer32Bit=false`.
- `SldWorks.Application.33`, genel `SldWorks.Application` ve `SolidWorks_PID_*` ROT moniker'larını sırayla deneyen bağlantı fabrikası.
- Doğrudan `CLSIDFromProgID` + `GetActiveObject` COM köprüsü; yönetilen ProgID/type-library çözümlemesinin önüne geçiş.
- `TYPE_E_ELEMENTNOTFOUND (0x8002802B)` dahil aday bağlantı hatalarında sonraki adaylara geçiş.
- Her aday için `RevisionNumber()` ile 33.x sürüm doğrulaması; yanlış sürüm veya okunamayan adayın serbest bırakılması.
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

Sonuç: **BAŞARILI — 101 kontrol geçti.**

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
- Add-In derleme düzeltmeleri commit'i: `7e89aeabe391cef98034d30a182fbb628569b4ea`
- CI: <https://github.com/Erhan-CRY/isg-kamera/actions/runs/48241949755>
- Çalışan birim testi: **47** (43 önceki test + 2 Add-In kimliği testi + 2 COM sözleşme testi)
- Standalone EXE artefaktı: `mekotek-cad-phase1-standalone` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48241949755/artifacts/16254074542>)
- Add-In artefaktı: `mekotek-cad-phase1-addin` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48241949755/artifacts/16254099562>)
- Test sonuçları: `mekotek-cad-phase1-test-results` (<https://github.com/Erhan-CRY/isg-kamera/actions/runs/48241949755/artifacts/16255260818>)

Derleme sırasında bulunan ve düzeltilen net48 uyumluluk sorunları:

- `IsExternalInit` gerektiren `init` erişimcileri → `set`
- `dynamic` COM için `Microsoft.CSharp` referansı
- Void STA işlemleri için `Action` aşırı yüklemesi
- WPF `Cursors` namespace'i
- xUnit 2.9.2 ile uyumlu, ortam değişkenine göre keşfedilen entegrasyon testi
- Task Pane `DisplayWindowFromHandlex64` çağrısı için erken bağlanmış `ITaskpaneView` COM projeksiyonu
- `ElementHost` için geçersiz WPF `Window` argümanı isteyen klavye interop çağrısının kaldırılması

### `0x8002802B` bağlantı hatası düzeltmesi

Kullanıcının bildirdiği `TYPE_E_ELEMENTNOTFOUND` hatası, önceki `Marshal.GetActiveObject("SldWorks.Application.33")` çağrısında yakalanmıyor ve ilk aday başarısız olduğunda hiçbir yedek denenmeden yukarı kaçıyordu. Yeni fabrika:

1. `SldWorks.Application.33` adayını doğrudan COM ROT üzerinden dener.
2. `0x8002802B`, `MK_E_UNAVAILABLE` ve `ClassNotRegistered` durumlarını aday başarısızlığı olarak işler.
3. Genel `SldWorks.Application` adayına geçer.
4. Çalışan `SLDWORKS` süreçleri için `SolidWorks_PID_<pid>` moniker'larını dener.
5. Bulunan her adayda `RevisionNumber()` ana sürümünün 33 olduğunu doğrular.
6. Yanlış sürüm veya doğrulanamayan adayı serbest bırakır; kullanıcının mevcut oturumu "oturum yok" gibi değerlendirip yeni bir oturum başlatmaz.

Bu düzeltme birim testleri ve Windows CI tarafından doğrulanmıştır. Ancak hatanın kullanıcının makinesindeki COM/type-library kaydından kaynaklanan kısmı yalnızca gerçek SolidWorks 2025 oturum testiyle kesin olarak doğrulanabilir.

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
