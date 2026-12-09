using System.Runtime.InteropServices;

namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// SOLIDWORKS ITaskpaneView için minimum erken bağlanmış (early-bound) COM
/// projeksiyonu. DisplayWindowFromHandlex64 yalnızca erken bağlanmayla
/// kullanılabilir; dynamic çağrı yanlış aşırı yükleme seçebilir.
/// </summary>
[ComImport]
[Guid("0EDDBA0E-9B07-419E-A4EA-3409DBF12D40")]
[InterfaceType(ComInterfaceType.InterfaceIsIDispatch)]
[TypeLibType(0x1050)]
internal interface ITaskpaneView
{
    [DispId(5)]
    bool ShowView();

    [DispId(6)]
    bool HideView();

    [DispId(7)]
    bool DeleteView();

    [DispId(13)]
    bool DisplayWindowFromHandlex64(long windowHandle);
}
