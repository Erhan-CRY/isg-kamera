using System;
using System.Runtime.InteropServices;

namespace MEKOTEK.CAD.SolidWorks.Com;

/// <summary>
/// SolidWorks COM kayıtlarını .NET'in yönetilen ProgID/type-library çözümlemesine
/// göndermeden sorgular. GetActiveObject HRESULT'ı çağıran tarafa taşınır; böylece
/// TYPE_E_ELEMENTNOTFOUND gibi aday kayıt hataları diğer adaylar denenmeden
/// önce yukarı kaçmaz.
/// </summary>
internal static class NativeCom
{
    private const uint ClsctxLocalServer = 4;
    private const int EFail = unchecked((int)0x80004005);

    private static readonly Guid IidIUnknown = new Guid("00000000-0000-0000-C000-000000000046");

    public static object? GetActiveObject(string progId, out int hResult)
    {
        Guid clsid;
        hResult = CLSIDFromProgID(progId, out clsid);
        if (hResult < 0)
        {
            return null;
        }

        object? application = null;
        hResult = GetActiveObject(ref clsid, IntPtr.Zero, out application);
        if (hResult < 0)
        {
            return null;
        }

        if (application is null)
        {
            hResult = EFail;
        }

        return application;
    }

    public static object? CreateInstance(string progId, out int hResult)
    {
        Guid clsid;
        hResult = CLSIDFromProgID(progId, out clsid);
        if (hResult < 0)
        {
            return null;
        }

        object? application = null;
        Guid iidIUnknown = IidIUnknown;
        hResult = CoCreateInstance(
            ref clsid,
            IntPtr.Zero,
            ClsctxLocalServer,
            ref iidIUnknown,
            out application);

        if (hResult < 0)
        {
            return null;
        }

        if (application is null)
        {
            hResult = EFail;
        }

        return application;
    }

    [DllImport("ole32.dll", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern int CLSIDFromProgID(
        [MarshalAs(UnmanagedType.LPWStr)] string progId,
        out Guid clsid);

    [DllImport("oleaut32.dll", ExactSpelling = true)]
    private static extern int GetActiveObject(
        ref Guid clsid,
        IntPtr reserved,
        [MarshalAs(UnmanagedType.IUnknown)] out object? application);

    [DllImport("ole32.dll", ExactSpelling = true)]
    private static extern int CoCreateInstance(
        ref Guid clsid,
        IntPtr outer,
        uint classContext,
        ref Guid interfaceId,
        [MarshalAs(UnmanagedType.IUnknown)] out object? application);
}
