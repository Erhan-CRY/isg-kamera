using MEKOTEK.CAD.Core.Models;
using Xunit;

namespace MEKOTEK.CAD.Tests.Core;

public sealed class SolidWorksVersionTests
{
    [Theory]
    [InlineData("33.0.0", 33)]
    [InlineData("33.5.0", 33)]
    [InlineData(" 33.4.1 ", 33)]
    [InlineData("34.0.0", 34)]
    public void TryGetMajorVersion_reads_first_segment(string revision, int expected)
    {
        bool result = SolidWorksVersion.TryGetMajorVersion(revision, out int actual);

        Assert.True(result);
        Assert.Equal(expected, actual);
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData(" ")]
    [InlineData("abc")]
    [InlineData("-1.0.0")]
    public void TryGetMajorVersion_rejects_invalid_values(string? revision)
    {
        Assert.False(SolidWorksVersion.TryGetMajorVersion(revision, out _));
    }

    [Fact]
    public void Expected_version_is_solidworks_2025_revision_33()
    {
        Assert.Equal(33, SolidWorksVersion.Expected2025MajorVersion);
        Assert.Equal("SldWorks.Application.33", SolidWorksVersion.VersionSpecificProgId);
    }
}
