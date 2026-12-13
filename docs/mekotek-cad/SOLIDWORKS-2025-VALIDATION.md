# SolidWorks 2025 Gerçek Ortam Doğrulama Kılavuzu

Bu belge Aşama 1'in SolidWorks tarafındaki kabul testlerini tanımlar. Testler sahte COM nesnesiyle geçirilmez.

## Ön koşullar

- Windows 10 veya Windows 11 x64
- SolidWorks 2025 kurulu ve en az bir kez başlatılmış
- Aynı Windows kullanıcısıyla çalışan bir SolidWorks oturumu
- .NET Framework 4.8
- Çözümün Release olarak derlenmiş olması

## Test 1 — Mevcut oturuma bağlantı

1. SolidWorks 2025'i açın.
2. Bir parça dosyası açın.
3. `MEKOTEK.CAD.UI.exe` uygulamasını çalıştırın.
4. **Etkin oturum yoksa SolidWorks 2025'i arka planda başlat** seçeneğini kaldırın.
5. **SolidWorks 2025'e Bağlan** düğmesine basın.

Beklenen sonuç:

- Durum: **Bağlandı**
- `RevisionNumber 33.x.x`
- Kaynak: `ExistingSession`
- SolidWorks penceresinin görünürlüğu ve kullanıcı kontrolü değişmez.
- Açık parça dokümanı kapatılmaz.
- İkinci bir SolidWorks penceresi/oturumu başlatılmaz.

### Önceki `0x8002802B` hatasının yeniden testi

Daha önce "Eleman bulunamadı / `TYPE_E_ELEMENTNOTFOUND`" alan makinede:

1. Yeni Add-In publish paketini çıkarın; eski build klasörünü değil, PIA 33.0.0 içeren paketi kullanın.
2. SolidWorks 2025'i kapatın ve `Install-MEKOTEKAddIn.cmd` dosyasını aynı Windows hesabı için yönetici olarak çalıştırın.
3. SolidWorks 2025'i açın ve **Araçlar > Eklentiler** içinden MEKOTEK'i etkinleştirin.
4. Task Pane'deki bağlantı durumunu ve `%LOCALAPPDATA%\MEKOTEK\AddIn\mekotek-addin.log` dosyasını kontrol edin.
5. Ayrı olarak standalone UI bağlantısını da deniyorsanız, onu da yeniden publish edilmiş dosyalardan çalıştırın.

Beklenen sonuç:

- Add-In `ProvidedByHost` kaynağıyla bağlanır; host tarafından sağlanan nesne kullanılır.
- `RevisionNumber 33.x` doğrulanır.
- `0x8002802B` için `RevisionNumber` artık `dynamic/IDispatch` değil, 2025 PIA'nın erken bağlanmış `ISldWorks` arayüzünden çağrılır.
- Standalone yedek oturum araması `SolidWorks_PID_<pid>` display name'i ROT üzerinden bulur; `0x800401E4` üreten `BindToMoniker` yolunu kullanmaz.
- Çalışan SolidWorks süreci bulunup erişilemezse uygulama bunu "oturum yok" sayıp yeni oturum başlatmaz.

Bir hata sürerse logdaki tam HRESULT, SolidWorks Service Pack ve Windows kullanıcı/yönetici düzeyi kaydedilmelidir.

## Test 2 — Aktif doküman okuma

1. Test 1 başarılıyken SolidWorks'te farklı bir parçaya geçin.
2. **Aktif Dokümanı Oku** düğmesine basın.

Beklenen sonuç:

- Gerçek doküman başlığı günlüğe yazılır.
- Doküman türü `Part` olarak görünür.
- Dosya yolu ve varsa aktif konfigürasyon okunur.
- Arayüz donmaz.

## Test 3 — Bağlantıyı kesme

1. **Bağlantıyı Kes** düğmesine basın.

Beklenen sonuç:

- Durum **Bağlı değil** olur.
- SolidWorks 2025 açık kalır.
- Açık dokümanlar korunur.

## Test 4 — Yeni arka plan oturumu

1. SolidWorks 2025 kapalıyken uygulamayı çalıştırın.
2. **Etkin oturum yoksa SolidWorks 2025'i arka planda başlat** seçeneğini işaretli bırakın.
3. Bağlanın.

Beklenen sonuç:

- Kaynak: `CreatedByMekotek`
- `RevisionNumber 33.x.x`
- Oturum arka planda ve kullanıcı kontrolünde değildir.
- Uygulama kapanırken yalnızca MEKOTEK'un başlattığı bu arka plan oturumu kapatılır.
- Mevcut kullanıcı oturumu asla kapatılmaz.

## Test 5 — Yanlış sürüm reddi

SolidWorks 2024 veya 2026 kurulu bir makinede, 2025 etkin oturumu olmadan:

```powershell
$env:MEKOTEK_SOLIDWORKS_INTEGRATION = "1"
$env:MEKOTEK_SOLIDWORKS_ALLOW_START = "0"
dotnet test .\MEKOTEK.CAD.Tests\MEKOTEK.CAD.Tests.csproj -c Release --filter "Category=SolidWorksIntegration"
```

Beklenen sonuç:

- Bağlantı başarısızdır.
- `RevisionNumber` 33 değilse hata mesajı gerçek sürümü belirtir.
- Başka bir SolidWorks sürümüyle işlem başlatılmaz.

## Test 6 — Eksik dosya ve desteklenmeyen uzantı

Birim testleri `MEKOTEK.CAD.Tests` projesinde çalıştırılır:

- `bulunmayan-parca.SLDPRT` → bağlantı kurulmadan "bulunamadı" sonucu.
- `parca.stl` → bağlantı kurulmadan "desteklenmiyor" sonucu.

## Test 7 — SolidWorks içi COM Add-In

1. `ADDIN-INSTALLATION.md` kılavuzuna göre yeni publish paketini çıkarın ve `Install-MEKOTEKAddIn.cmd` dosyasını yönetici olarak çalıştırın.
2. SolidWorks 2025'i başlatın.
3. **Araçlar > Eklentiler** içinde **MEKOTEK CAD AUTOMATION** kaydını görün ve etkinleştirin.
4. CommandManager'da MEKOTEK grubunu veya yedek **MEKOTEK** menüsünü kontrol edin.
5. **MEKOTEK Paneli** komutunu çalıştırın.

Beklenen sonuç:

- Task Pane içinde WPF paneli açılır.
- Panel mevcut SolidWorks 2025 oturumuna bağlanır; kaynak `ProvidedByHost` olur.
- `RevisionNumber 33.x` doğrulanır.
- Yeni bir SolidWorks penceresi başlatılmaz.
- **Aktif Dokümanı Oku** gerçek doküman bilgilerini gösterir.
- Add-In kapatıldığında veya SolidWorks kapanırken Task Pane ve menü temizlenir; açık doküman kapanmaz.

## Test 8 — Tekrarlı yükleme/kaldırma dayanıklılığı

1. Test 7 başarılıyken bir parça dokümanını açık bırakın.
2. **Araçlar > Eklentiler** içinden MEKOTEK'i devre dışı bırakıp yeniden etkinleştirin.
3. Bunu en az üç kez tekrarlayın.
4. Her döngüde **MEKOTEK Paneli** komutunu çalıştırın ve **Aktif Dokümanı Oku** sonucunu kontrol edin.
5. Son olarak Add-In'i etkin bırakıp SolidWorks'i normal şekilde kapatın ve yeniden açın.

Beklenen sonuç:

- Her döngüde tek bir MEKOTEK Task Pane sekmesi ve komut grubu bulunur.
- Yinelenen menü, sekme veya COM referansı birikmez.
- Açık doküman ve kullanıcı çalışması korunur.
- SolidWorks kapanırken çökme olmaz; yeniden açılışta Add-In tekrar yüklenebilir.
- Görev yöneticisinde ikinci bir `SLDWORKS.exe` süreci oluşmaz.

## Kaydedilmesi gereken kanıtlar

Gerçek makinede her test için:

- Tarih ve SolidWorks SP sürümü
- Windows sürümü
- Test adı
- Beklenen sonuç
- Gerçek sonuç
- Ekran görüntüsü veya TRX çıktısı
- Varsa hata mesajı ve HRESULT

Bu kanıtlar olmadan gerçek SolidWorks uyumluluğu "doğrulandı" olarak raporlanmayacaktır.
