# MEKOTEK CAD AUTOMATION — Çevrimdışı Windows paketi

Bu paket, mevcut **Aşama 1** uygulamasını Windows 10/11 x64 bilgisayara internet bağlantısı olmadan kurup çalıştırmak için hazırlanır. Programın çalışma sırasında çevrimiçi hizmete ihtiyacı yoktur; SolidWorks'e yerel COM arayüzü üzerinden bağlanır. GitHub Actions paketini indirmek için ilk indirme sırasında internet gerekir. Paket bilgisayara indirildikten sonra kurulum ve Aşama 1'in temel kullanımı çevrimdışı yapılabilir.

## Paket ve kapsam

Windows CI, `mekotek-cad-phase1-offline-windows-x64` adlı indirilebilir ZIP artefaktını üretir. GitHub deposundaki **Actions** bölümünde mevcut dalın başarılı **MEKOTEK CAD - Phase 1** çalışmasını açıp bu artefaktı indirin. Pakette standalone uygulama, isteğe bağlı gerçek SolidWorks COM Add-In, kurulum/kaldırma betikleri, build bilgisi, lisans ve ilişkili kaynak kod bulunur. ZIP'in içindeki `Install-MEKOTEK.cmd` iki bileşen için seçim ekranı açar. Artefaktın saklama süresi GitHub deposunun Actions ayarlarına bağlıdır; indirdiğiniz paketi yerel olarak saklayın.

Bu bir **MSI veya imzalı Setup.exe değildir**; çevrimdışı bir ZIP artefaktı ve Windows PowerShell kurulum betiklerinden oluşur. GitHub Actions artefaktını bir kez çıkarınca `Install-MEKOTEK.cmd` kök klasörde bulunur. Kod imzalama sertifikası olmadığı için yayıncı imzası sunulmaz. PowerShell başlatıcıları yalnızca bu kurulum işlemi için yeni bir süreçte `ExecutionPolicy Bypass` kullanır; Windows'un kalıcı yürütme ilkesi değiştirilmez. Yönetilen bir bilgisayarda kurum politikasına aykırıysa çalıştırmayın. Yalnızca güvendiğiniz kaynaktan aldığınız paketi çalıştırın.

`SHA256SUMS.txt` paket içindeki dosyaların SHA-256 değerlerini listeler. İsteğe bağlı doğrulama için paketin kökünde PowerShell açıp şu komutları çalıştırabilirsiniz:

```powershell
Get-Content .\SHA256SUMS.txt | ForEach-Object {
    $expected, $relativePath = $_ -split '  ', 2
    $actual = (Get-FileHash -LiteralPath (Join-Path $PWD $relativePath) -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actual -ne $expected) { throw "SHA-256 uyuşmuyor: $relativePath" }
}
```

Kurulum için gerekenler:

- Windows 10/11 x64 (AMD64)
- .NET Framework 4.8 veya daha yenisi; kurulum betiği sürümü yerel kayıt defterinden doğrular ve runtime indirmez
- SolidWorks 2025 x64; CAD bağlantı/üretim işlevi için gereklidir, bu program SolidWorks lisansı sağlamaz
- Add-In seçeneğinde, kurulum/kaldırma sırasında SolidWorks kapalı olmalı ve UAC yönetici izni verilmelidir

## Kurulum

1. Paketi bir kez indirin ve ZIP'in **tamamını** ayrı bir klasöre çıkarın. İnternet bağlantısını bundan sonra kesebilirsiniz.
2. Çıkardığınız klasörde `Install-MEKOTEK.cmd` dosyasını çalıştırın.
3. Seçiminizi yapın:
   - **Standalone**: uygulama yalnızca oturum açmış Windows kullanıcısı için `%LOCALAPPDATA%\Programs\MEKOTEK\CAD Automation` altına kurulur; yönetici izni istemez.
   - **SolidWorks Add-In**: gerçek `ISwAddin` COM Add-In, 64-bit RegAsm ile kaydedilir ve `%ProgramFiles%\MEKOTEK\CAD Add-In` altına kurulur; UAC onayı gerekir. UAC penceresinde aynı Windows hesabını kullanın.
   - **İkisi**: önce standalone, ardından Add-In kurulur.
4. Add-In'i seçtiyseniz SolidWorks 2025'i tamamen kapatın. Kurulumdan sonra açıp **Araçlar > Eklentiler (Tools > Add-Ins)** içinde **MEKOTEK CAD AUTOMATION** öğesini etkinleştirin. İsteğe bağlı olarak **Başlangıç (Start Up)** kutusunu da seçin.
5. Standalone için Başlat menüsündeki **MEKOTEK CAD AUTOMATION** kısayolunu çalıştırın.

Kurulum betikleri ağdan dosya indirmez, telemetry/hesap girişi istemez ve CAD modelini hiçbir servise yüklemez. Bu paket kapsamındaki uygulama kodunda web istemcisi veya ağ istemcisi kullanılmıyor; SolidWorks erişimi yerel COM ile yapılır. SolidWorks'ün kendi lisans/kurulum gereksinimleri bu paketten bağımsızdır.

## Güncelleme ve dosyaların korunması

- Standalone hedef klasöründe MEKOTEK kurulum işareti yoksa kurulum betiği mevcut içeriğin üzerine yazmayı reddeder.
- Aynı MEKOTEK standalone kurulumu varsa dosyaları güncellemeden önce açık onay ister. Başka kısayolları değiştirmez.
- Kurulumdan önce MEKOTEK uygulamasını, Add-In güncellemesinden/kaldırmasından önce SolidWorks'ü kapatın.
- Kullanıcı günlükleri, CAD modelleri ve kurulum klasörü dışındaki dosyalar kurulup kaldırılmaz. Kaldırma işlemi yalnızca MEKOTEK standalone uygulama klasörünü ve hedefi MEKOTEK uygulamasına ait olan Başlat menüsü kısayolunu kaldırır.
- İndirdiğiniz ZIP'i saklarsanız daha sonra çevrimdışı kaldırma betiklerine de erişebilirsiniz.

## Kaldırma

1. ZIP'i çıkardığınız klasörde `Uninstall-MEKOTEK.cmd` dosyasını çalıştırın.
2. Standalone, Add-In veya ikisi için seçim yapın. Standalone kaldırma açık onay ister. Add-In kaldırma SolidWorks'ün kapalı olmasını ve aynı kullanıcı hesabında UAC yetkisi verilmesini gerektirir.
3. Standalone kaldırılırken `%LOCALAPPDATA%\MEKOTEK` altındaki günlükler/kullanıcı dosyaları silinmez. Add-In kaldırılırken SolidWorks kayıtları ve varsayılan kurulum klasörü kaldırılır.

Bileşenleri ayrıca da kurup kaldırabilirsiniz: standalone betikleri paketin `Tools` klasöründe, Add-In betikleri `AddIn` klasöründedir.

## Gerçekten çevrimdışı çalışma sınırı

Bu sürüm yalnızca SolidWorks 2025 oturumuna bağlanmayı ve aktif dokümanın başlık, yol, tür ve konfigürasyon bilgisini okumayı sağlar. DXF/DWG, PDF/STEP, Excel BOM, montaj analizi, nesting veya üretime hazır rapor üretimi bu pakette **tamamlanmış değildir**. Bu nedenle üretim çıktısı olarak kullanmayın. Gerçek SolidWorks 2025 içinde Add-In yükleme ve COM callback kabul testi ayrıca yapılmalıdır; CI bu bilgisayardaki SolidWorks oturumunu doğrulamaz.

Lisans metni ve paketle gelen kaynak için ZIP'teki `LICENSE` ve `Source` klasörünü inceleyin. Bu paket kişisel çevrimdışı deneme içindir; lisans metnini değiştirmez ve lisans yükümlülüklerini kaldırmaz.
