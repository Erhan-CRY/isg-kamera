using System;
using System.Linq;
using System.Reflection;
using System.Runtime.InteropServices;
using MEKOTEK.CAD.AddIn;
using Xunit;

namespace MEKOTEK.CAD.Tests.AddIn;

public sealed class AddInComContractTests
{
    [Fact]
    public void Addin_class_exposes_the_official_SwAddin_contract()
    {
        Type addinType = typeof(MekotekAddin);

        Assert.True(addinType.IsVisible);
        Assert.True(Attribute.IsDefined(addinType, typeof(ComVisibleAttribute)));
        Assert.True(addinType.IsDefined(typeof(GuidAttribute), false));
        Assert.True(addinType.IsDefined(typeof(ProgIdAttribute), false));
        Assert.True(typeof(ISwAddin).IsAssignableFrom(addinType));
        Assert.Equal(new Guid("DA306A0D-EAC5-4406-8610-B1DA805D9270"), typeof(ISwAddin).GUID);
    }

    [Fact]
    public void Task_pane_projection_is_early_bound_IDispatch_with_the_correct_IID()
    {
        Type taskPaneType = typeof(MekotekAddin).Assembly.GetType(
            "MEKOTEK.CAD.AddIn.ITaskpaneView",
            throwOnError: true)!;

        Assert.True(taskPaneType.IsImport);
        Assert.Equal(new Guid("0EDDBA0E-9B07-419E-A4EA-3409DBF12D40"), taskPaneType.GUID);
        Assert.Equal(
            ComInterfaceType.InterfaceIsIDispatch,
            taskPaneType.GetCustomAttribute<InterfaceTypeAttribute>()!.Value);

        MethodInfo displayMethod = taskPaneType.GetMethods()
            .Single(method => method.Name == "DisplayWindowFromHandlex64");
        Assert.Equal(13, displayMethod.GetCustomAttribute<DispIdAttribute>()!.Value);
        Assert.Equal(typeof(long), displayMethod.GetParameters().Single().ParameterType);
        Assert.Equal(typeof(bool), displayMethod.ReturnType);

        foreach (string methodName in new[] { "ShowView", "HideView", "DeleteView" })
        {
            MethodInfo lifecycleMethod = taskPaneType.GetMethods()
                .Single(method => method.Name == methodName);
            Assert.Equal(typeof(void), lifecycleMethod.ReturnType);
        }
    }
}
