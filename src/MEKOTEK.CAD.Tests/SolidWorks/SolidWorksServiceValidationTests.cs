using System;
using System.Threading.Tasks;
using MEKOTEK.CAD.SolidWorks;
using Xunit;

namespace MEKOTEK.CAD.Tests.SolidWorks;

public sealed class SolidWorksServiceValidationTests
{
    [Fact]
    public async Task Unsupported_file_is_rejected_before_any_COM_connection()
    {
        using var service = new SolidWorksService();

        var result = await service.OpenDocumentAsync("parca.stl");

        Assert.False(result.Success);
        Assert.False(service.IsConnected);
        Assert.Contains("uzantısı", result.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public async Task Missing_file_is_reported_without_creating_a_session()
    {
        using var service = new SolidWorksService();

        var result = await service.OpenDocumentAsync("bulunmayan-parca.SLDPRT");

        Assert.False(result.Success);
        Assert.False(service.IsConnected);
        Assert.Contains("bulunamadı", result.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public async Task Host_attachment_requires_a_real_COM_object()
    {
        using var service = new SolidWorksService();

        await Assert.ThrowsAsync<ArgumentException>(() => service.AttachAsync(new object()));
    }

    [Fact]
    public async Task Disconnect_without_connection_is_safe()
    {
        using var service = new SolidWorksService();

        await service.DisconnectAsync();

        Assert.False(service.IsConnected);
    }
}
