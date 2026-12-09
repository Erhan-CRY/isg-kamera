using System;
using MEKOTEK.CAD.Core.Options;
using Xunit;

namespace MEKOTEK.CAD.Tests.Core;

public sealed class SolidWorksOptionsTests
{
    [Fact]
    public void Defaults_are_safe_for_background_automation()
    {
        var options = new SolidWorksOptions();

        Assert.Equal(SolidWorksStartupMode.AttachOrStart, options.StartupMode);
        Assert.False(options.ShowSessionWhenStarted);
        options.Validate();
    }

    [Fact]
    public void Invalid_startup_mode_is_rejected()
    {
        var options = new SolidWorksOptions
        {
            StartupMode = (SolidWorksStartupMode)999
        };

        Assert.Throws<ArgumentOutOfRangeException>(() => options.Validate());
    }
}
