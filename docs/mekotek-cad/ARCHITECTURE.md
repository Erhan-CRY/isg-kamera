# Mimari

## Katman sınırları

```text
MEKOTEK.CAD.UI (WPF)
        │
        ▼
MEKOTEK.CAD.Core (sözleşmeler, modeller, ortak kurallar)
        ▲
        │
MEKOTEK.CAD.SolidWorks (gerçek COM erişimi, STA, oturum yaşam döngüsü)
        │
        ├── MEKOTEK.CAD.Drawing      (Aşama 4)
        ├── MEKOTEK.CAD.SheetMetal   (Aşama 3)
        ├── MEKOTEK.CAD.Export       (Aşama 3/5)
        ├── MEKOTEK.CAD.Assembly     (Aşama 2/6)
        │
MEKOTEK.CAD.Database (SQLite) ◄── MEKOTEK.CAD.Reporting (Aşama 8)
```

- **Core:** SolidWorks tiplerini veya DLL'lerini bilmez. Bağlantı sonucu, doküman kimliği, desteklenen dosyalar ve hizmet sözleşmeleri burada tanımlanır.
- **SolidWorks:** COM nesnelerinin oluşturulması, sürüm doğrulaması, STA kuyruğu, salt okunur doküman açma ve RCW temizliği burada yapılır.
- **UI:** Yalnızca `ISolidWorksService` sözleşmesini kullanır. `async/await` ile çalışır ve COM thread'ini bloklamaz.
- **Drawing / SheetMetal / Export / Assembly:** Henüz boş proje iskeletleridir. İşlevsel kod kendi aşamasında eklenecektir.
- **Database:** SQLite sağlayıcısı projeye eklenmiştir; şema ve analiz kayıtları Aşama 2'de uygulanacaktır.
- **AddIn:** `ISwAddin` COM giriş noktası, `regasm /codebase` kaydı, CommandGroup/yedek menü ve WPF Task Pane uygulaması hazırdır. Host verdiği oturumu ödünç alır; ortak SolidWorks hizmetini kullanır ve kapanışta UI/COM kaynaklarını temizler. Task Pane'in yalnızca erken bağlanmayla çalışan `DisplayWindowFromHandlex64` metodu için minimum `ITaskpaneView` COM projeksiyonu kullanılır.
- **Tests:** Birim testleri ve gerçek SolidWorks gerektiren ayrı bir entegrasyon kategorisi içerir.

## SolidWorks 2025 bağlantı politikası

1. Standalone bağlantıda önce `SldWorks.Application.33`, ardından genel `SldWorks.Application` ProgID'si denenir.
2. Bunlar başarısızsa çalışan `SLDWORKS` süreçlerinin `SolidWorks_PID_<pid>` ROT display name kayıtları ROT enumerasyonu ile bulunup `IRunningObjectTable.GetObject` üzerinden alınır; metin `Marshal.BindToMoniker`'a verilmez.
3. `0x8002802B`, `MK_E_UNAVAILABLE` ve `ClassNotRegistered` aday başarısızlığı sayılır; sonraki adaya geçilir.
4. `RevisionNumber()` ve kullanılan SolidWorks API üyeleri 2025 PIA 33.0.0 içindeki erken bağlanmış `ISldWorks`/`IModelDoc2` arayüzleriyle çağrılır. Ana sürüm **33** olmalıdır.
5. Add-In, `ConnectToSW` callback'inde SolidWorks'ün verdiği `thisSw` nesnesini erken bağlanmış `ISldWorks` arayüzüne dönüştürür; ROT araması veya yeni oturum başlatma yapılmaz.
6. Etkin oturum yoksa ve ayar izin veriyorsa yalnızca aynı sürüme özel COM sınıfı başlatılır.
7. Başka bir sürüm tespit edilirse bağlantı başarısız olur; dosya işleme başlatılmaz.
8. Mevcut oturumun `Visible` veya `UserControl` ayarı değiştirilmez.
9. Yalnızca MEKOTEK tarafından başlatılan oturum `ShowSessionWhenStarted` ayarına göre yapılandırılır.
10. `ShutdownOwnedSessionAsync` yalnızca MEKOTEK'un başlattığı ve kullanıcı kontrolünde olmayan oturumu kapatır.

## STA ve COM yaşam döngüsü

- `StaExecutor`, arka planda tek bir STA thread başlatır.
- Bütün standalone COM çağrıları bu thread'e sıralı görevler olarak iletilir.
- Thread döngüsü Windows mesaj pompasını çalıştırır.
- COM çağrısı başladıktan sonra iptal edilmez; iptal yalnızca henüz başlamamış kuyruk öğelerine uygulanır.
- Ara doküman, konfigürasyon ve yönetici RCW'leri `finally` bloklarında `FinalReleaseComObject` ile serbest bırakılır.
- Host tarafından `AttachAsync` ile verilen uygulama nesnesinin sahipliği hostta kalır; hizmet bu referansı `Disconnect` sırasında serbest bırakmaz.
- Add-In kapanışında host referansı, menü/CommandGroup ve Task Pane RCW'leri yalnızca Add-In tarafından serbest bırakılır.
- `Dispose` son bir serbest bırakma işlemi kuyruğa alır; UI thread'ini sonsuza kadar bekletmemek için kuyruk kapanışında sınırlı bekleme uygular.

## Doküman açma kuralları

- Desteklenen uzantılar: `SLDPRT`, `SLDASM`, `SLDDRW`, `STEP`, `STP`, `IGES`, `IGS`, `X_T`, `X_B`.
- Yerel dosyalar uygun SolidWorks doküman tipiyle, ithal formatlar `swDocNone` ile açılır.
- `OpenDoc6` seçenekleri: `swOpenDocOptions_Silent | swOpenDocOptions_ReadOnly`.
- Orijinal dosya üzerine yazılmaz.
- `OpenDoc6` hata ve uyarı bit maskeleri sonucuyla birlikte döndürülür; montajda eksik referans varsa sonuç başarılı olsa da `HasLoadIssues=true` olur.
- Açılan dokümanın kapatılması çağıran işleme aittir. Aşama 1'de kullanıcı dokümanını sessizce kapatan bir metot yoktur.

## Erken bağlanmış SolidWorks COM

COM çağrıları, `Visiativ.SOLIDWORKS.Interop` NuGet paketinin **33.0.0** sürümündeki SolidWorks 2025 PIA türleriyle derlenir. Çalışma zamanı arayüzleri `ISldWorks`, `IModelDoc2`, `IConfigurationManager` ve `IConfiguration` üzerinden vtable çağrısı yapar; API adlarının `IDispatch`/type-library üzerinden çözülmesine bağlı kalmaz. Bu, bildirilen `0x8002802B` `RevisionNumber` hatasını hedefleyen değişikliktir.

- `EmbedInteropTypes` etkinleştirilmez; PIA bağımlılıkları Add-In publish klasörüne kopyalanır.
- CI derlemesi için SolidWorks lisansı/kurulumu gerekmez; NuGet restore gerekir.
- Add-In'i çalıştıran bilgisayarda SolidWorks 2025 x64 ve .NET Framework 4.8 gerekir.
- API çağrılarının gerçek host davranışı yalnızca kurulu SolidWorks 2025 içinde kabul testleriyle doğrulanabilir.

## Güvenlik ve üretim sınırı

Aşama 1 yalnızca bağlantı ve doküman kimliği okuma altyapısıdır. Lazer kesime uygun DXF, teknik resim veya BOM bu aşamada üretilmez. Üretim onayı için Aşama 8'deki geometri ve ölçek kontrolleri uygulanmadan çıktılar onaylanmış kabul edilmeyecektir.

## Kaynaklar

- [SOLIDWORKS 2025 API Help — OpenDoc6](https://help.solidworks.com/2025/english/api/sldworksapi/SolidWorks.Interop.sldworks~SolidWorks.Interop.sldworks.ISldWorks~OpenDoc6.html)
- [SOLIDWORKS 2025 API Help — ISwAddin](https://help.solidworks.com/2025/english/api/swpublishedapi/SolidWorks.interop.swpublished~SolidWorks.interop.swpublished.ISwAddin.html)
- [CodeStack — Standalone bağlantı ve ProgID mantığı](https://www.codestack.net/solidworks-api/getting-started/stand-alone/)
- [CodeStack — COM Add-in mimarisi](https://www.codestack.net/solidworks-api/getting-started/add-ins/)
