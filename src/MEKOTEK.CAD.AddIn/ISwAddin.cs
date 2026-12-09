using System.Runtime.InteropServices;

namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// SOLIDWORKS'un resmi ISwAddin sözleşmesi. IID ve vtable düzeni PIA olmadan
/// doğru tanımlandığı için SOLIDWORKS aynı arayüzü QI ile bulur.
/// </summary>
[ComVisible(true)]
[ComImport]
[Guid("DA306A0D-EAC5-4406-8610-B1DA805D9270")]
[InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface ISwAddin
{
    [PreserveSig]
    bool ConnectToSW([In, MarshalAs(UnmanagedType.IDispatch)] object thisSw, [In] int cookie);

    [PreserveSig]
    bool DisconnectFromSW();
}
