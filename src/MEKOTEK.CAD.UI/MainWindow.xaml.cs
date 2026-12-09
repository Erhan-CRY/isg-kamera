using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Windows;
using System.Windows.Input;
using System.Windows.Media;
using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.Core.Options;
using MEKOTEK.CAD.SolidWorks;

namespace MEKOTEK.CAD.UI;

public partial class MainWindow : Window
{
    private readonly SolidWorksOptions _solidWorksOptions;
    private readonly SolidWorksService _solidWorksService;
    private bool _allowClose;

    public MainWindow()
    {
        InitializeComponent();
        _solidWorksOptions = new SolidWorksOptions
        {
            StartupMode = SolidWorksStartupMode.AttachOrStart,
            ShowSessionWhenStarted = false
        };
        _solidWorksService = new SolidWorksService(_solidWorksOptions);
        Closing += OnClosingAsync;
    }

    private async void Connect_Click(object sender, RoutedEventArgs e)
    {
        SetBusy(true);
        AppendLog("SolidWorks 2025 bağlantı isteği gönderiliyor...");

        try
        {
            _solidWorksOptions.StartupMode = AllowStartCheckBox.IsChecked == true
                ? SolidWorksStartupMode.AttachOrStart
                : SolidWorksStartupMode.AttachOnly;
            _solidWorksOptions.ShowSessionWhenStarted = false;

            SolidWorksConnectionResult result = await _solidWorksService.ConnectAsync();
            UpdateConnectionUi(result);
            AppendLog(result.Message);
        }
        catch (Exception exception)
        {
            ShowFault(exception);
        }
        finally
        {
            SetBusy(false);
        }
    }

    private async void Inspect_Click(object sender, RoutedEventArgs e)
    {
        SetBusy(true);
        AppendLog("Aktif SolidWorks dokümanı okunuyor...");

        try
        {
            SolidWorksDocumentInfo? document = await _solidWorksService.GetActiveDocumentAsync();
            if (document is null)
            {
                AppendLog("SolidWorks 2025 içinde açık aktif doküman yok.");
                return;
            }

            AppendLog($"Doküman: {document.Title}");
            AppendLog($"Tür: {document.DocumentType}");
            AppendLog($"Yol: {(string.IsNullOrWhiteSpace(document.FilePath) ? "(kaydedilmemiş)" : document.FilePath)}");
            AppendLog($"Konfigürasyon: {(string.IsNullOrWhiteSpace(document.ConfigurationName) ? "(yok)" : document.ConfigurationName)}");
        }
        catch (Exception exception)
        {
            ShowFault(exception);
        }
        finally
        {
            SetBusy(false);
        }
    }

    private async void Disconnect_Click(object sender, RoutedEventArgs e)
    {
        SetBusy(true);
        AppendLog("SolidWorks COM referansı serbest bırakılıyor; oturum kapatılmıyor...");

        try
        {
            await _solidWorksService.DisconnectAsync();
            UpdateConnectionUi(SolidWorksConnectionResult.Failed("Bağlantı kesildi."));
            StatusDot.Fill = (Brush)FindResource("MekotekLightGray");
            AppendLog("Bağlantı kesildi. SolidWorks oturumu açık bırakıldı.");
        }
        catch (Exception exception)
        {
            ShowFault(exception);
        }
        finally
        {
            SetBusy(false);
        }
    }

    private void FutureModule_Click(object sender, RoutedEventArgs e)
    {
        AppendLog("Ana Sayfa seçili. Diğer modüller ilgili geliştirme aşamasında etkinleştirilecektir.");
    }

    private async void OnClosingAsync(object? sender, CancelEventArgs e)
    {
        if (_allowClose)
        {
            return;
        }

        // WPF'nin son pencere kapandığında process'i hemen sonlandırmasını önleyerek
        // COM temizliğinin tamamlanmasını bekle.
        e.Cancel = true;
        SetBusy(true);

        try
        {
            // Yalnızca bu uygulamanın başlattığı arka plan oturumu kapatılabilir.
            // Mevcut kullanıcı oturumunda güvenli red davranışı çalışır ve bağlantı kesilir.
            await _solidWorksService.ShutdownOwnedSessionAsync();
        }
        catch (Exception exception)
        {
            Debug.WriteLine("MEKOTEK sahibi oturum kapanışı tamamlanmadı: " + exception);
            try
            {
                await _solidWorksService.DisconnectAsync();
            }
            catch (Exception disconnectException)
            {
                Debug.WriteLine("MEKOTEK bağlantı kapanışı başarısız: " + disconnectException);
            }
        }
        finally
        {
            try
            {
                _solidWorksService.Dispose();
            }
            catch (Exception exception)
            {
                Debug.WriteLine("MEKOTEK kaynak temizliği başarısız: " + exception);
            }

            _allowClose = true;
            Close();
        }
    }

    private void UpdateConnectionUi(SolidWorksConnectionResult result)
    {
        StatusDot.Fill = result.Success
            ? (Brush)FindResource("MekotekSuccess")
            : (Brush)FindResource("MekotekError");

        StatusText.Text = result.Success ? "Bağlandı" : "Bağlı değil";
        RevisionText.Text = result.Success
            ? $"RevisionNumber {result.RevisionNumber} · {result.Source}"
            : "Beklenen: RevisionNumber 33.x";
        ConnectionMessage.Text = result.Message;

        ConnectButton.IsEnabled = !result.Success;
        InspectButton.IsEnabled = result.Success;
        DisconnectButton.IsEnabled = result.Success;
    }

    private void ShowFault(Exception exception)
    {
        StatusDot.Fill = (Brush)FindResource("MekotekError");
        StatusText.Text = "Bağlantı hatası";
        ConnectionMessage.Text = exception.Message;
        ConnectButton.IsEnabled = true;
        InspectButton.IsEnabled = false;
        DisconnectButton.IsEnabled = false;
        AppendLog("HATA: " + exception);
    }

    private void SetBusy(bool isBusy)
    {
        ConnectButton.IsEnabled = !isBusy && !_solidWorksService.IsConnected;
        InspectButton.IsEnabled = !isBusy && _solidWorksService.IsConnected;
        DisconnectButton.IsEnabled = !isBusy && _solidWorksService.IsConnected;
        AllowStartCheckBox.IsEnabled = !isBusy;
        Cursor = isBusy ? Cursors.Wait : Cursors.Arrow;
    }

    private void AppendLog(string message)
    {
        LogBox.AppendText($"[{DateTime.Now:HH:mm:ss}] {message}{Environment.NewLine}");
        LogBox.ScrollToEnd();
    }
}
