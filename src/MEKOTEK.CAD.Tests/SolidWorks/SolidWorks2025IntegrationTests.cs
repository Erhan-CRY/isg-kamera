using System;
using System.Threading.Tasks;
using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.Core.Options;
using MEKOTEK.CAD.SolidWorks;
using Xunit;

namespace MEKOTEK.CAD.Tests.SolidWorks;

/// <summary>
/// Bu testler demo veya sahte COM nesnesi kullanmaz. Gerçek SolidWorks 2025
/// kurulu bir Windows makinesinde aşağıdaki ortam değişkenleriyle etkinleştirilir:
/// MEKOTEK_SOLIDWORKS_INTEGRATION=1
/// MEKOTEK_SOLIDWORKS_ALLOW_START=1 (etkin oturum yoksa yeni oturum başlatmak için)
/// </summary>
[Trait("Category", "SolidWorksIntegration")]
public sealed class SolidWorks2025IntegrationTests
{
    [SolidWorksIntegrationFact]
    public async Task Connects_to_real_solidworks_2025_and_validates_revision_33()
    {
        bool allowStart = Environment.GetEnvironmentVariable("MEKOTEK_SOLIDWORKS_ALLOW_START") == "1";
        var options = new SolidWorksOptions
        {
            StartupMode = allowStart ? SolidWorksStartupMode.AttachOrStart : SolidWorksStartupMode.AttachOnly,
            ShowSessionWhenStarted = false
        };

        using var service = new SolidWorksService(options);

        try
        {
            SolidWorksConnectionResult result = await service.ConnectAsync();

            Assert.True(result.Success, result.Message);
            Assert.Equal(SolidWorksVersion.Expected2025MajorVersion, result.MajorVersion);
            Assert.StartsWith("33.", result.RevisionNumber);
            Assert.True(service.IsConnected);
        }
        finally
        {
            await service.DisconnectAsync();
        }
    }
}

/// <summary>
/// Ortam değişkeni test keşfi sırasında okunur; böylece test gerçek SolidWorks
/// yokken çalıştırılmamış gibi davranmaz, açıkça skipped olarak raporlanır.
/// </summary>
public sealed class SolidWorksIntegrationFactAttribute : FactAttribute
{
    public SolidWorksIntegrationFactAttribute()
    {
        if (Environment.GetEnvironmentVariable("MEKOTEK_SOLIDWORKS_INTEGRATION") != "1")
        {
            Skip = "Gerçek SolidWorks 2025 entegrasyon testi etkin değil.";
        }
    }
}
