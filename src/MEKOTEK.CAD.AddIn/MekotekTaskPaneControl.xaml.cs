using System;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.Core.Options;
using MEKOTEK.CAD.SolidWorks;

namespace MEKOTEK.CAD.AddIn;

public partial class MekotekTaskPaneControl : UserControl
{
    private readonly object _hostApplication;
    private SolidWorksService? _service;
    private bool _initializing;
    private bool _shutdownRequested;

    public MekotekTaskPaneControl(object hostApplication)
    {
        InitializeComponent();
        _hostApplication = hostApplication ?? throw new ArgumentNullException(nameof(hostApplication));
        Loaded += OnLoadedAsync;
    }

    public Task InitializeAsync()
    {
        return InitializeCoreAsync();
    }

    public async Task InspectAsync()
    {
        if (_shutdownRequested)
        {
            return;
        }

        if (_service is null || !_service.IsConnected)
        {
            await InitializeCoreAsync().ConfigureAwait(true);
        }

        if (_shutdownRequested || _service is null || !_service.IsConnected)
        {
            AppendLog("Aktif doküman okunamadı; SolidWorks host bağlantısı hazır değil.");
            return;
        }

        SetBusy(true);
        AppendLog("Aktif SolidWorks dokümanı okunuyor...");

        try
        {
            SolidWorksDocumentInfo? document = await _service.GetActiveDocumentAsync().ConfigureAwait(true);
            if (_shutdownRequested)
            {
                return;
            }

            if (document is null)
            {
                AppendLog("SolidWorks içinde açık aktif doküman yok.");
                return;
            }

            AppendLog($"Doküman: {document.Title}");
            AppendLog($"Tür: {document.DocumentType}");
            AppendLog($"Yol: {(string.IsNullOrWhiteSpace(document.FilePath) ? "(kaydedilmemiş)" : document.FilePath)}");
            AppendLog($"Konfigürasyon: {(string.IsNullOrWhiteSpace(document.ConfigurationName) ? "(yok)" : document.ConfigurationName)}");
        }
        catch (Exception exception)
        {
            if (!_shutdownRequested)
            {
                ShowError(exception);
            }
        }
        finally
        {
            if (!_shutdownRequested)
            {
                SetBusy(false);
            }
        }
    }

    public void Shutdown()
    {
        _shutdownRequested = true;
        try
        {
            _service?.Dispose();
        }
        finally
        {
            _service = null;
        }
    }

    private async void OnLoadedAsync(object sender, RoutedEventArgs e)
    {
        await InitializeCoreAsync().ConfigureAwait(true);
    }

    private async Task InitializeCoreAsync()
    {
        if (_shutdownRequested || _initializing)
        {
            return;
        }

        if (_service is null)
        {
            _service = new SolidWorksService(new SolidWorksOptions
            {
                StartupMode = SolidWorksStartupMode.AttachOnly,
                ShowSessionWhenStarted = false
            });
        }

        if (_service.IsConnected)
        {
            return;
        }

        _initializing = true;
        SetBusy(true);
        AppendLog("SOLIDWORKS host oturumuna bağlanılıyor; yeni oturum başlatılmayacak.");

        try
        {
            SolidWorksConnectionResult result = await _service.AttachAsync(_hostApplication).ConfigureAwait(true);
            if (_shutdownRequested)
            {
                return;
            }

            UpdateConnectionUi(result);
            AppendLog(result.Message);
        }
        catch (Exception exception)
        {
            if (!_shutdownRequested)
            {
                ShowError(exception);
            }
        }
        finally
        {
            _initializing = false;
            if (!_shutdownRequested)
            {
                SetBusy(false);
            }
        }
    }

    private async void Inspect_Click(object sender, RoutedEventArgs e)
    {
        await InspectAsync().ConfigureAwait(true);
    }

    private async void Reconnect_Click(object sender, RoutedEventArgs e)
    {
        await InitializeCoreAsync().ConfigureAwait(true);
    }

    private void UpdateConnectionUi(SolidWorksConnectionResult result)
    {
        StatusText.Text = result.Success ? "SolidWorks 2025 hostuna bağlandı" : "Bağlantı kurulamadı";
        StatusText.Foreground = result.Success ? Brushes.DarkGreen : Brushes.DarkRed;
        RevisionText.Text = result.Success
            ? $"RevisionNumber {result.RevisionNumber} · {result.Source}"
            : "Beklenen: RevisionNumber 33.x";
        InspectButton.IsEnabled = result.Success;
        ReconnectButton.IsEnabled = !result.Success;
    }

    private void ShowError(Exception exception)
    {
        StatusText.Text = "SolidWorks host bağlantı hatası";
        StatusText.Foreground = Brushes.DarkRed;
        RevisionText.Text = exception.Message;
        InspectButton.IsEnabled = false;
        ReconnectButton.IsEnabled = true;
        AppendLog("HATA: " + exception.Message);
    }

    private void SetBusy(bool isBusy)
    {
        InspectButton.IsEnabled = !isBusy && _service?.IsConnected == true;
        ReconnectButton.IsEnabled = !isBusy && _service?.IsConnected != true;
        Cursor = isBusy ? Cursors.Wait : Cursors.Arrow;
    }

    private void AppendLog(string message)
    {
        if (_shutdownRequested)
        {
            return;
        }

        LogBox.AppendText($"[{DateTime.Now:HH:mm:ss}] {message}{Environment.NewLine}");
        LogBox.ScrollToEnd();
    }
}
