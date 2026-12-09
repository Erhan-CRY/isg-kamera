using System;
using MEKOTEK.CAD.AddIn;
using Xunit;

namespace MEKOTEK.CAD.Tests.AddIn;

public sealed class AddInIdentityTests
{
    [Fact]
    public void COM_identity_is_stable_and_valid()
    {
        Guid clsid = new Guid(AddInIdentity.Clsid);

        Assert.NotEqual(Guid.Empty, clsid);
        Assert.Equal("93133D25-4E79-4500-8444-0FCA5BA51CD1", clsid.ToString("D").ToUpperInvariant());
        Assert.Equal("MEKOTEK.CAD.AddIn", AddInIdentity.ProgId);
    }

    [Fact]
    public void Command_group_id_is_in_the_addin_range()
    {
        Assert.True(AddInIdentity.CommandGroupId >= 1);
        Assert.True(AddInIdentity.CommandGroupId <= 65535);
    }
}
