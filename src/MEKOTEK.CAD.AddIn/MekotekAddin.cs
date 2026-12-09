using System;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows.Forms.Integration;
using MEKOTEK.CAD.Core.Models;
using Microsoft.Win32;

namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// SOLIDWORKS süreci içinde çalışan COM giriş noktası. Host nesnesi yeni bir
/// SolidWorks oturumu başlatılmadan doğrudan kullanılır; tüm ortak işlemler
/// MEKOTEK.CAD.SolidWorks hizmetine aktarılır.
/// </summary>
[ComVisible(true)]
[Guid(AddInIdentity.Clsid)]
[ProgId(AddInIdentity.ProgId)]
[ClassInterface(ClassInterfaceType.AutoDual)]
public sealed class MekotekAddin : ISwAddin
{
    private const int SwDocNone = 0;
    private const int MenuAndToolbarItem = 3; // swMenuItem (1) | swToolbarItem (2)

    private readonly object _sync = new object();

    private object? _application;
    private object? _commandManager;
    private object? _commandGroup;
    private ITaskpaneView? _taskPane;
    private ElementHost? _elementHost;
    private MekotekTaskPaneControl? _taskPaneControl;
    private int _cookie;
    private bool _fallbackMenuCreated;
    private bool _connected;

    public bool ConnectToSW(object thisSw, int cookie)
    {
        try
        {
            if (thisSw is null || !Marshal.IsComObject(thisSw))
            {
                throw new ArgumentException("SOLIDWORKS geçerli bir COM uygulama nesnesi geçmedi.", nameof(thisSw));
            }

            lock (_sync)
            {
                if (_connected)
                {
                    return true;
                }

                _application = thisSw;
                _cookie = cookie;
            }

            dynamic application = thisSw;
            string revisionNumber = Convert.ToString(application.RevisionNumber()) ?? string.Empty;
            if (!SolidWorksVersion.TryGetMajorVersion(revisionNumber, out int majorVersion)
                || majorVersion != SolidWorksVersion.Expected2025MajorVersion)
            {
                throw new InvalidOperationException(
                    $"Bu eklenti SolidWorks 2025 içindir. Algılanan RevisionNumber={revisionNumber}.");
            }

            bool callbackReady = Convert.ToBoolean(application.SetAddinCallbackInfo2(0, this, cookie));
            if (!callbackReady)
            {
                throw new InvalidOperationException("SetAddinCallbackInfo2 başarısız oldu.");
            }

            AddInDiagnostics.Info($"ConnectToSW başarılı. RevisionNumber={revisionNumber}, Cookie={cookie}.");

            bool commandUiCreated = false;
            try
            {
                commandUiCreated = CreateCommandGroup();
            }
            catch (Exception exception)
            {
                AddInDiagnostics.Error("CommandGroup oluşturulamadı; menü yedeği denenecek.", exception);
            }

            if (!commandUiCreated)
            {
                CreateFallbackMenu();
            }

            bool taskPaneCreated = false;
            try
            {
                taskPaneCreated = CreateTaskPane();
            }
            catch (Exception exception)
            {
                AddInDiagnostics.Error("Task Pane oluşturulamadı.", exception);
            }

            if (!commandUiCreated && !taskPaneCreated && !_fallbackMenuCreated)
            {
                throw new InvalidOperationException("Menü, CommandGroup ve Task Pane oluşturulamadı.");
            }

            lock (_sync)
            {
                _connected = true;
            }

            _ = InitializeTaskPaneAsync();
            return true;
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("ConnectToSW başarısız.", exception);
            Cleanup();
            return false;
        }
    }

    public bool DisconnectFromSW()
    {
        try
        {
            AddInDiagnostics.Info("DisconnectFromSW çağrıldı.");
            Cleanup();
            return true;
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("DisconnectFromSW sırasında beklenmeyen hata.", exception);
            return false;
        }
        finally
        {
            GC.Collect();
            GC.WaitForPendingFinalizers();
            GC.Collect();
        }
    }

    /// <summary>SOLIDWORKS CommandManager/menü callback'i.</summary>
    public void ShowPanel()
    {
        try
        {
            ITaskpaneView? taskPane;
            lock (_sync)
            {
                taskPane = _taskPane;
            }

            taskPane?.ShowView();
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Task Pane gösterilemedi.", exception);
        }
    }

    /// <summary>SOLIDWORKS CommandManager/menü callback'i.</summary>
    public void ShowActiveDocument()
    {
        _ = InspectActiveDocumentAsync();
    }

    /// <summary>SOLIDWORKS komutunun etkin olup olmadığını döndürür.</summary>
    public int EnableCommand()
    {
        lock (_sync)
        {
            return _connected ? 1 : 0;
        }
    }

    [ComRegisterFunction]
    public static void Register(Type type)
    {
        string guid = type.GUID.ToString("B").ToUpperInvariant();
        using (RegistryKey localMachine = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64))
        using (RegistryKey addIn = localMachine.CreateSubKey(@"SOFTWARE\SolidWorks\AddIns\" + guid))
        {
            // HKLM only registers the add-in with the manager. Per-user startup
            // preference belongs in HKCU and must not be overwritten on upgrade.
            addIn.SetValue(null, 0, RegistryValueKind.DWord);
            addIn.SetValue("Title", AddInIdentity.Title, RegistryValueKind.String);
            addIn.SetValue("Description", AddInIdentity.Description, RegistryValueKind.String);
        }

        using (RegistryKey currentUser = RegistryKey.OpenBaseKey(RegistryHive.CurrentUser, RegistryView.Registry64))
        using (RegistryKey startup = currentUser.CreateSubKey(@"Software\SolidWorks\AddInsStartup\" + guid))
        {
            if (startup.GetValue(null) is null)
            {
                startup.SetValue(null, 1, RegistryValueKind.DWord);
            }
        }
    }

    [ComUnregisterFunction]
    public static void Unregister(Type type)
    {
        string guid = type.GUID.ToString("B").ToUpperInvariant();
        using (RegistryKey localMachine = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64))
        using (RegistryKey currentUser = RegistryKey.OpenBaseKey(RegistryHive.CurrentUser, RegistryView.Registry64))
        {
            localMachine.DeleteSubKeyTree(@"SOFTWARE\SolidWorks\AddIns\" + guid, false);
            currentUser.DeleteSubKeyTree(@"Software\SolidWorks\AddInsStartup\" + guid, false);
        }
    }

    private bool CreateCommandGroup()
    {
        object? application;
        int cookie;
        lock (_sync)
        {
            application = _application;
            cookie = _cookie;
        }

        if (application is null)
        {
            return false;
        }

        _commandManager = ((dynamic)application).GetCommandManager(cookie);
        if (_commandManager is null)
        {
            return false;
        }

        string[] mainIcons = AddInIconProvider.CreateMainIcons();
        string[] commandIcons = AddInIconProvider.CreateCommandIconStrips();
        int errors = 0;

        _commandGroup = ((dynamic)_commandManager).CreateCommandGroup2(
            AddInIdentity.CommandGroupId,
            AddInIdentity.Title,
            AddInIdentity.Description,
            AddInIdentity.ProgId,
            -1,
            true,
            ref errors);

        if (_commandGroup is null || errors != 0)
        {
            AddInDiagnostics.Error($"CreateCommandGroup2 başarısız. Hata kodu={errors}.", null);
            return false;
        }

        dynamic group = _commandGroup;
        TrySetIcon(() => group.MainIconList = mainIcons);
        TrySetIcon(() => group.IconList = commandIcons);
        TrySetIcon(() => group.LargeIconList = commandIcons);
        TrySetIcon(() => group.SmallIconList = commandIcons);
        TrySetIcon(() => group.LargeMainIcon = mainIcons[3]);
        TrySetIcon(() => group.SmallMainIcon = mainIcons[0]);

        group.HasMenu = true;
        group.HasToolbar = true;
        group.AddCommandItem2(
            "MEKOTEK Paneli",
            -1,
            "MEKOTEK CAD AUTOMATION panelini açar",
            string.Empty,
            0,
            nameof(ShowPanel),
            nameof(EnableCommand),
            0,
            MenuAndToolbarItem);
        group.AddCommandItem2(
            "Aktif Dokümanı Oku",
            -1,
            "Aktif SolidWorks dokümanının gerçek bilgilerini okur",
            string.Empty,
            0,
            nameof(ShowActiveDocument),
            nameof(EnableCommand),
            1,
            MenuAndToolbarItem);

        bool activated = Convert.ToBoolean(group.Activate());
        AddInDiagnostics.Info($"CommandGroup Activate={activated}.");
        return activated;
    }

    private void CreateFallbackMenu()
    {
        try
        {
            object? application;
            int cookie;
            lock (_sync)
            {
                application = _application;
                cookie = _cookie;
            }

            if (application is null)
            {
                return;
            }

            dynamic app = application;
            try
            {
                app.RemoveMenu(SwDocNone, "MEKOTEK", null);
            }
            catch
            {
                // İlk kurulumda menü bulunmayabilir.
            }

            string[] mainIcons = AddInIconProvider.CreateMainIcons();
            string[] images = { mainIcons[0], mainIcons[1], mainIcons[2] };
            int menuResult = Convert.ToInt32(app.AddMenu(SwDocNone, "MEKOTEK", 1));
            if (menuResult == 0)
            {
                AddInDiagnostics.Error("AddMenu başarısız.", null);
                return;
            }

            _fallbackMenuCreated = true;
            app.AddMenuItem5(
                SwDocNone,
                cookie,
                "MEKOTEK Paneli@MEKOTEK",
                0,
                nameof(ShowPanel),
                nameof(EnableCommand),
                "MEKOTEK CAD AUTOMATION panelini açar",
                images);
            app.AddMenuItem5(
                SwDocNone,
                cookie,
                "Aktif Dokümanı Oku@MEKOTEK",
                1,
                nameof(ShowActiveDocument),
                nameof(EnableCommand),
                "Aktif SolidWorks dokümanını okur",
                images);
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Yedek menü oluşturulamadı.", exception);
        }
    }

    private bool CreateTaskPane()
    {
        object? application;
        lock (_sync)
        {
            application = _application;
        }

        if (application is null)
        {
            return false;
        }

        string iconPath = AddInIconProvider.CreateTaskPaneIcon();
        _taskPane = (ITaskpaneView)((dynamic)application).CreateTaskpaneView2(iconPath, AddInIdentity.Title);
        if (_taskPane is null)
        {
            return false;
        }

        _taskPaneControl = new MekotekTaskPaneControl(application);
        _elementHost = new ElementHost
        {
            Child = _taskPaneControl,
            Dock = System.Windows.Forms.DockStyle.Fill
        };

        // This COM method is early-bound only; dynamic binding can select the
        // obsolete DisplayWindowFromHandle overload with a different signature.
        IntPtr handle = _elementHost.Handle;
        ElementHost.EnableModelessKeyboardInterop(_elementHost);
        bool displayed = _taskPane.DisplayWindowFromHandlex64(handle.ToInt64());
        if (!displayed)
        {
            return false;
        }

        _taskPane.ShowView();
        AddInDiagnostics.Info("Task Pane görüntülendi.");
        return true;
    }

    private async Task InitializeTaskPaneAsync()
    {
        try
        {
            MekotekTaskPaneControl? control;
            lock (_sync)
            {
                control = _taskPaneControl;
            }

            if (control is not null)
            {
                await control.InitializeAsync().ConfigureAwait(true);
            }
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Task Pane bağlantısı hazırlanamadı.", exception);
        }
    }

    private async Task InspectActiveDocumentAsync()
    {
        try
        {
            MekotekTaskPaneControl? control;
            lock (_sync)
            {
                control = _taskPaneControl;
            }

            if (control is not null)
            {
                await control.InspectAsync().ConfigureAwait(true);
            }
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Aktif doküman okunamadı.", exception);
        }
    }

    private static void TrySetIcon(Action action)
    {
        try
        {
            action();
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Info("İkon özelliği bu SolidWorks sürümünde desteklenmiyor: " + exception.Message);
        }
    }

    private void Cleanup()
    {
        object? application;
        object? commandManager;
        object? commandGroup;
        ITaskpaneView? taskPane;
        ElementHost? elementHost;
        MekotekTaskPaneControl? taskPaneControl;
        bool removeFallbackMenu;

        lock (_sync)
        {
            application = _application;
            commandManager = _commandManager;
            commandGroup = _commandGroup;
            taskPane = _taskPane;
            elementHost = _elementHost;
            taskPaneControl = _taskPaneControl;
            removeFallbackMenu = _fallbackMenuCreated;

            _application = null;
            _commandManager = null;
            _commandGroup = null;
            _taskPane = null;
            _elementHost = null;
            _taskPaneControl = null;
            _fallbackMenuCreated = false;
            _connected = false;
        }

        try
        {
            if (application is not null && removeFallbackMenu)
            {
                ((dynamic)application).RemoveMenu(SwDocNone, "MEKOTEK", null);
            }
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Yedek menü kaldırılamadı.", exception);
        }

        try
        {
            if (commandManager is not null)
            {
                ((dynamic)commandManager).RemoveCommandGroup(AddInIdentity.CommandGroupId);
            }
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("CommandGroup kaldırılamadı.", exception);
        }

        try
        {
            if (taskPane is not null)
            {
                taskPane.DeleteView();
            }
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("Task Pane silinemedi.", exception);
        }

        if (taskPaneControl is not null)
        {
            try
            {
                taskPaneControl.Shutdown();
            }
            catch (Exception exception)
            {
                AddInDiagnostics.Error("Task Pane kontrolü kapatılamadı.", exception);
            }
        }

        if (elementHost is not null)
        {
            try
            {
                elementHost.Dispose();
            }
            catch (Exception exception)
            {
                AddInDiagnostics.Error("Task Pane host kontrolü kapatılamadı.", exception);
            }
        }

        ReleaseComObject(taskPane);
        ReleaseComObject(commandGroup);
        ReleaseComObject(commandManager);
        ReleaseComObject(application);
    }

    private static void ReleaseComObject(object? comObject)
    {
        if (comObject is null || !Marshal.IsComObject(comObject))
        {
            return;
        }

        try
        {
            Marshal.FinalReleaseComObject(comObject);
        }
        catch (Exception exception)
        {
            AddInDiagnostics.Error("COM nesnesi serbest bırakılamadı.", exception);
        }
    }
}
