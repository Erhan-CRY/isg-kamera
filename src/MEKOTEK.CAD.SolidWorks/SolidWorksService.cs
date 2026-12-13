using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using MEKOTEK.CAD.Core.Abstractions;
using MEKOTEK.CAD.Core.Errors;
using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.Core.Options;
using MEKOTEK.CAD.Core.Primitives;
using MEKOTEK.CAD.SolidWorks.Com;
using MEKOTEK.CAD.SolidWorks.Threading;
using SolidWorks.Interop.sldworks;

namespace MEKOTEK.CAD.SolidWorks;

/// <summary>
/// SolidWorks 2025 COM oturum yaşam döngüsünü yöneten gerçek hizmet uygulaması.
/// Bütün COM erişimleri <see cref="StaExecutor"/> üzerinde, tek STA thread'inde yapılır.
/// Bu sınıf demo verisi üretmez; başarı sonucu yalnızca RevisionNumber doğrulamasından
/// ve gerçek COM doküman çağrılarından sonra döner.
/// </summary>
public sealed class SolidWorksService : ISolidWorksService
{
    private readonly ComApplicationFactory _factory = new ComApplicationFactory();
    private readonly StaExecutor _executor;
    private readonly SolidWorksOptions _options;
    private readonly object _sync = new object();

    private object? _application;
    private bool _ownsApplicationReference;
    private bool _sessionCreatedByMekotek;
    private SolidWorksSessionSource _sessionSource;
    private int _disposed;

    public SolidWorksService(SolidWorksOptions? options = null)
    {
        _options = options ?? new SolidWorksOptions();
        _options.Validate();
        _executor = new StaExecutor("MEKOTEK SolidWorks STA");
    }

    public bool IsConnected => Volatile.Read(ref _disposed) == 0 && _application is not null;

    public SolidWorksConnectionState State { get; private set; } = SolidWorksConnectionState.Disconnected;

    public async Task<SolidWorksConnectionResult> ConnectAsync(CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();
        _options.Validate();
        State = SolidWorksConnectionState.Connecting;

        try
        {
            return await _executor.InvokeAsync(ConnectCore, cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            State = SolidWorksConnectionState.Disconnected;
            throw;
        }
        catch (Exception exception)
        {
            State = SolidWorksConnectionState.Faulted;
            throw new SolidWorksOperationException("SolidWorks bağlantı işlemi başarısız oldu.", exception);
        }
    }

    public async Task<SolidWorksConnectionResult> AttachAsync(
        object comApplication,
        CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();
        if (comApplication is null)
        {
            throw new ArgumentNullException(nameof(comApplication));
        }

        if (!Marshal.IsComObject(comApplication))
        {
            throw new ArgumentException("Host tarafından geçerli bir SolidWorks COM nesnesi verilmelidir.", nameof(comApplication));
        }

        State = SolidWorksConnectionState.Connecting;

        try
        {
            return await _executor.InvokeAsync(
                () => EstablishApplication(comApplication, SolidWorksSessionSource.ProvidedByHost),
                cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            State = SolidWorksConnectionState.Disconnected;
            throw;
        }
        catch (Exception exception)
        {
            State = SolidWorksConnectionState.Faulted;
            throw new SolidWorksOperationException("Host SolidWorks oturumuna bağlanılamadı.", exception);
        }
    }

    public async Task DisconnectAsync(CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();

        try
        {
            await _executor.InvokeAsync(DisconnectCore, cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception exception)
        {
            State = SolidWorksConnectionState.Faulted;
            throw new SolidWorksOperationException("SolidWorks bağlantısı serbest bırakılamadı.", exception);
        }
    }

    public async Task ShutdownOwnedSessionAsync(CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();

        try
        {
            await _executor.InvokeAsync(ShutdownOwnedSessionCore, cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception exception)
        {
            State = SolidWorksConnectionState.Faulted;
            throw new SolidWorksOperationException("MEKOTEK tarafından başlatılan SolidWorks oturumu kapatılamadı.", exception);
        }
    }

    public async Task<OpenDocumentResult> OpenDocumentAsync(
        string filePath,
        string? configurationName = null,
        CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();

        if (!SupportedCadFiles.IsSupported(filePath))
        {
            return OpenDocumentResult.Failed("Dosya uzantısı desteklenmiyor.");
        }

        if (!File.Exists(filePath))
        {
            return OpenDocumentResult.Failed("SolidWorks dosyası bulunamadı.");
        }

        if (_application is null)
        {
            return OpenDocumentResult.Failed("Önce SolidWorks 2025 bağlantısı kurulmalıdır.");
        }

        string fullPath = Path.GetFullPath(filePath);
        CadDocumentType requestedType = SupportedCadFiles.GetDocumentType(fullPath);

        try
        {
            return await _executor.InvokeAsync(
                () => OpenDocumentCore(fullPath, requestedType, configurationName),
                cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception exception)
        {
            throw new SolidWorksOperationException("Doküman SolidWorks içinde açılamadı.", exception);
        }
    }

    public async Task<SolidWorksDocumentInfo?> GetActiveDocumentAsync(CancellationToken cancellationToken = default)
    {
        ThrowIfDisposed();

        if (_application is null)
        {
            return null;
        }

        try
        {
            return await _executor.InvokeAsync(GetActiveDocumentCore, cancellationToken).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception exception)
        {
            throw new SolidWorksOperationException("Aktif SolidWorks dokümanı okunamadı.", exception);
        }
    }

    private SolidWorksConnectionResult ConnectCore()
    {
        if (_application is not null)
        {
            try
            {
                return ReadAndValidateApplication(_application, _sessionSource);
            }
            catch (Exception exception)
            {
                ClearAndReleaseApplication();
                State = SolidWorksConnectionState.Faulted;
                return SolidWorksConnectionResult.Failed(
                    "Mevcut SolidWorks bağlantısı doğrulanamadı: " + exception.Message,
                    exception.HResult);
            }
        }

        object? application = null;
        bool ownsReference = false;
        bool createdByMekotek = false;

        try
        {
            if (_options.StartupMode != SolidWorksStartupMode.StartNew)
            {
                application = _factory.TryAttachToActive2025Session();
                ownsReference = application is not null;
            }

            if (application is null)
            {
                if (_options.StartupMode == SolidWorksStartupMode.AttachOnly)
                {
                    throw new SolidWorksOperationException(
                        "Etkin SolidWorks 2025 oturumu bulunamadı. SolidWorks 2025'i açıp yeniden deneyin.");
                }

                application = _factory.Create2025Session();
                ownsReference = true;
                createdByMekotek = true;
                ConfigureOwnedSession(application);
            }

            SolidWorksSessionSource source = createdByMekotek
                ? SolidWorksSessionSource.CreatedByMekotek
                : SolidWorksSessionSource.ExistingSession;

            // ReadAndValidateApplication bu noktada COM referansının sahipliğini hizmete devreder.
            return ReadAndValidateApplication(application, source);
        }
        catch (Exception exception)
        {
            if (application is not null && ownsReference)
            {
                ComLifetime.Release(application);
            }

            State = SolidWorksConnectionState.Faulted;
            return SolidWorksConnectionResult.Failed(
                "SolidWorks 2025 bağlantısı kurulamadı: " + exception.Message,
                exception.HResult);
        }
    }

    private SolidWorksConnectionResult EstablishApplication(
        object application,
        SolidWorksSessionSource source)
    {
        try
        {
            lock (_sync)
            {
                if (_application is not null && !ReferenceEquals(_application, application))
                {
                    throw new InvalidOperationException("Hizmet zaten başka bir SolidWorks oturumuna bağlı.");
                }
            }

            SolidWorksConnectionResult result = ReadAndValidateApplication(application, source);
            State = SolidWorksConnectionState.Connected;
            return result;
        }
        catch (Exception exception)
        {
            State = SolidWorksConnectionState.Faulted;
            return SolidWorksConnectionResult.Failed(
                "SolidWorks 2025 oturumu doğrulanamadı: " + exception.Message,
                exception.HResult);
        }
    }

    private SolidWorksConnectionResult ReadAndValidateApplication(
        object application,
        SolidWorksSessionSource source)
    {
        ISldWorks comApplication = (ISldWorks)application;
        string revisionNumber = comApplication.RevisionNumber() ?? string.Empty;

        if (!SolidWorksVersion.TryGetMajorVersion(revisionNumber, out int majorVersion)
            || majorVersion != SolidWorksVersion.Expected2025MajorVersion)
        {
            throw new SolidWorksOperationException(
                $"Etkin SolidWorks sürümü 2025 değil. RevisionNumber={revisionNumber}; beklenen ana sürüm=33.");
        }

        string message = source switch
        {
            SolidWorksSessionSource.CreatedByMekotek =>
                $"SolidWorks 2025 yeni oturum başlatıldı ve doğrulandı ({revisionNumber}).",
            SolidWorksSessionSource.ProvidedByHost =>
                $"Host sağladan SolidWorks 2025 oturumuna bağlanıldı ({revisionNumber}).",
            _ => $"Mevcut SolidWorks 2025 oturumuna bağlanıldı ({revisionNumber})."
        };

        lock (_sync)
        {
            _application = application;
            _ownsApplicationReference = source != SolidWorksSessionSource.ProvidedByHost;
            _sessionCreatedByMekotek = source == SolidWorksSessionSource.CreatedByMekotek;
            _sessionSource = source;
        }

        State = SolidWorksConnectionState.Connected;
        return SolidWorksConnectionResult.Connected(source, revisionNumber, majorVersion, message);
    }

    private void ConfigureOwnedSession(object application)
    {
        ISldWorks comApplication = (ISldWorks)application;
        comApplication.Visible = _options.ShowSessionWhenStarted;
        comApplication.UserControl = _options.ShowSessionWhenStarted;
    }

    private OpenDocumentResult OpenDocumentCore(
        string fullPath,
        CadDocumentType requestedType,
        string? configurationName)
    {
        object application = _application ?? throw new InvalidOperationException("SolidWorks bağlantısı kapalı.");
        ISldWorks comApplication = (ISldWorks)application;
        object? document = null;
        int loadErrors = 0;
        int loadWarnings = 0;

        try
        {
            int documentType = requestedType switch
            {
                CadDocumentType.Part => SolidWorksConstants.SwDocPart,
                CadDocumentType.Assembly => SolidWorksConstants.SwDocAssembly,
                CadDocumentType.Drawing => SolidWorksConstants.SwDocDrawing,
                _ => SolidWorksConstants.SwDocNone
            };

            document = comApplication.OpenDoc6(
                fullPath,
                documentType,
                SolidWorksConstants.SwOpenDocOptionsReadOnlySilent,
                configurationName ?? string.Empty,
                out loadErrors,
                out loadWarnings);

            if (document is null)
            {
                return OpenDocumentResult.Failed(
                    $"SolidWorks dokümanı açmayı reddetti. Hata kodu={loadErrors}, uyarı kodu={loadWarnings}.");
            }

            return OpenDocumentResult.Opened(ReadDocumentInfo(document, fullPath), loadErrors, loadWarnings);
        }
        finally
        {
            ComLifetime.Release(document);
        }
    }

    private SolidWorksDocumentInfo? GetActiveDocumentCore()
    {
        object application = _application ?? throw new InvalidOperationException("SolidWorks bağlantısı kapalı.");
        ISldWorks comApplication = (ISldWorks)application;
        object? document = comApplication.ActiveDoc;

        if (document is null)
        {
            return null;
        }

        try
        {
            return ReadDocumentInfo(document, string.Empty);
        }
        finally
        {
            ComLifetime.Release(document);
        }
    }

    private static SolidWorksDocumentInfo ReadDocumentInfo(object document, string fallbackPath)
    {
        IModelDoc2 comDocument = (IModelDoc2)document;
        string path = comDocument.GetPathName() ?? fallbackPath;
        string title = comDocument.GetTitle() ?? Path.GetFileName(path);
        CadDocumentType documentType = comDocument.GetType() switch
        {
            SolidWorksConstants.SwDocPart => CadDocumentType.Part,
            SolidWorksConstants.SwDocAssembly => CadDocumentType.Assembly,
            SolidWorksConstants.SwDocDrawing => CadDocumentType.Drawing,
            _ => CadDocumentType.Imported
        };

        string configurationName = string.Empty;
        object? configurationManager = comDocument.ConfigurationManager;
        try
        {
            if (configurationManager is not null)
            {
                IConfigurationManager manager = (IConfigurationManager)configurationManager;
                object? activeConfiguration = manager.ActiveConfiguration;
                try
                {
                    if (activeConfiguration is not null)
                    {
                        configurationName = ((IConfiguration)activeConfiguration).Name ?? string.Empty;
                    }
                }
                finally
                {
                    ComLifetime.Release(activeConfiguration);
                }
            }
        }
        finally
        {
            ComLifetime.Release(configurationManager);
        }

        return new SolidWorksDocumentInfo
        {
            FilePath = path,
            Title = title,
            DocumentType = documentType,
            ConfigurationName = configurationName
        };
    }

    private void DisconnectCore()
    {
        State = SolidWorksConnectionState.Disconnecting;
        object? application;
        bool ownsApplicationReference;

        lock (_sync)
        {
            application = _application;
            ownsApplicationReference = _ownsApplicationReference;
            _application = null;
            _ownsApplicationReference = false;
            _sessionCreatedByMekotek = false;
            _sessionSource = SolidWorksSessionSource.None;
        }

        // Host sağladığı COM referansı bu hizmet ödünç alır; sahipliği Add-In
        // veya standalone caller korur. Yalnızca bu hizmetin oluşturduğu/edindiği
        // referans serbest bırakılır.
        if (application is not null && ownsApplicationReference)
        {
            ComLifetime.Release(application);
        }

        State = SolidWorksConnectionState.Disconnected;
    }

    private void ClearAndReleaseApplication()
    {
        object? application;
        bool ownsApplicationReference;

        lock (_sync)
        {
            application = _application;
            ownsApplicationReference = _ownsApplicationReference;
            _application = null;
            _ownsApplicationReference = false;
            _sessionCreatedByMekotek = false;
            _sessionSource = SolidWorksSessionSource.None;
        }

        if (application is not null && ownsApplicationReference)
        {
            ComLifetime.Release(application);
        }
    }

    private void ShutdownOwnedSessionCore()
    {
        object? application;
        bool createdByMekotek;

        lock (_sync)
        {
            application = _application;
            createdByMekotek = _sessionCreatedByMekotek;
        }

        if (application is null || !createdByMekotek)
        {
            throw new InvalidOperationException("Kapatılacak bir MEKOTEK sahibi SolidWorks oturumu yok.");
        }

        ISldWorks comApplication = (ISldWorks)application;
        if (comApplication.UserControl)
        {
            throw new InvalidOperationException(
                "Kullanıcı kontrolündeki oturum otomatik kapatılmaz. Önce dokümanları güvenli şekilde kapatın.");
        }

        comApplication.ExitApp();
        DisconnectCore();
    }

    private void ThrowIfDisposed()
    {
        if (Volatile.Read(ref _disposed) != 0)
        {
            throw new ObjectDisposedException(nameof(SolidWorksService));
        }
    }

    public void Dispose()
    {
        if (Interlocked.Exchange(ref _disposed, 1) != 0)
        {
            return;
        }

        try
        {
            // Dispose içinde public metotta bulunan disposed kontrolünü tetiklememek için
            // son serbest bırakma işlemi doğrudan STA kuyruğuna gönderilir.
            _executor.InvokeAsync(DisconnectCore).GetAwaiter().GetResult();
        }
        finally
        {
            _executor.Dispose();
        }
    }
}
