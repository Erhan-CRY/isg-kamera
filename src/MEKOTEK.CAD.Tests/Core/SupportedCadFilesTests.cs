using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.Core.Primitives;
using Xunit;

namespace MEKOTEK.CAD.Tests.Core;

public sealed class SupportedCadFilesTests
{
    [Theory]
    [InlineData("parca.SLDPRT", CadDocumentType.Part)]
    [InlineData("montaj.sldasm", CadDocumentType.Assembly)]
    [InlineData("resim.SLDDRW", CadDocumentType.Drawing)]
    [InlineData("parca.step", CadDocumentType.Imported)]
    [InlineData("parca.stp", CadDocumentType.Imported)]
    [InlineData("parca.iges", CadDocumentType.Imported)]
    [InlineData("parca.igs", CadDocumentType.Imported)]
    [InlineData("parca.x_t", CadDocumentType.Imported)]
    [InlineData("parca.x_b", CadDocumentType.Imported)]
    public void All_requested_formats_are_recognized(string path, CadDocumentType expected)
    {
        Assert.True(SupportedCadFiles.IsSupported(path));
        Assert.Equal(expected, SupportedCadFiles.GetDocumentType(path));
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("parca.stl")]
    [InlineData("parca.pdf")]
    [InlineData("parca.sldprt.bak")]
    public void Unsupported_or_empty_values_are_rejected(string? path)
    {
        Assert.False(SupportedCadFiles.IsSupported(path));
    }
}
