using System;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.ComTypes;

namespace MEKOTEK.CAD.SolidWorks.Com;

/// <summary>
/// SolidWorks COM kaydına doğrudan erişir. ProgID üzerinden aktif nesne aramasında
/// .NET'in late-bound type-library çözümlemesini kullanmaz; süreç bazlı oturum için
/// de moniker metnini BindToMoniker'a vermek yerine ROT tablosunu tarar.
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

    /// <summary>
    /// ROT'tan tam display-name eşleşmesiyle bir çalışan nesne alır. SolidWorks'un
    /// "SolidWorks_PID_&lt;pid&gt;" kaydı, geçerli bir BindToMoniker display-name
    /// sözdizimi değildir; bu nedenle moniker önce ROT'tan bulunup GetObject ile alınır.
    /// </summary>
    public static object? GetRunningObjectByDisplayName(string displayName)
    {
        if (string.IsNullOrWhiteSpace(displayName))
        {
            throw new ArgumentException("ROT display name boş olamaz.", nameof(displayName));
        }

        IBindCtx? bindContext = null;
        IRunningObjectTable? runningObjectTable = null;
        IEnumMoniker? monikers = null;

        try
        {
            int hResult = CreateBindCtx(0, out bindContext);
            if (hResult < 0)
            {
                Marshal.ThrowExceptionForHR(hResult);
            }

            if (bindContext is null)
            {
                throw new COMException("CreateBindCtx nesne döndürmedi.", EFail);
            }

            bindContext.GetRunningObjectTable(out runningObjectTable);
            if (runningObjectTable is null)
            {
                return null;
            }

            runningObjectTable.EnumRunning(out monikers);
            if (monikers is null)
            {
                return null;
            }

            var monikerBuffer = new IMoniker[1];

            while (monikers.Next(1, monikerBuffer, IntPtr.Zero) == 0)
            {
                IMoniker? moniker = monikerBuffer[0];
                monikerBuffer[0] = null!;
                if (moniker is null)
                {
                    continue;
                }

                try
                {
                    string currentName;
                    try
                    {
                        moniker.GetDisplayName(bindContext, null, out currentName);
                    }
                    catch (Exception exception) when (exception is COMException || exception is UnauthorizedAccessException)
                    {
                        // Bazı ROT moniker'ları display name vermez; sonraki kayda geç.
                        continue;
                    }

                    if (!string.Equals(currentName, displayName, StringComparison.OrdinalIgnoreCase))
                    {
                        continue;
                    }

                    try
                    {
                        runningObjectTable.GetObject(moniker, out object runningObject);
                        if (runningObject is not null)
                        {
                            return runningObject;
                        }
                    }
                    catch (Exception exception) when (exception is COMException || exception is UnauthorizedAccessException)
                    {
                        // Eşleşen kayıt kapatılmakta olabilir; ROT taramasını sürdür.
                    }
                }
                finally
                {
                    ReleaseComObject(moniker);
                }
            }

            return null;
        }
        finally
        {
            ReleaseComObject(monikers);
            ReleaseComObject(runningObjectTable);
            ReleaseComObject(bindContext);
        }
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

    private static void ReleaseComObject(object? value)
    {
        if (value is not null && Marshal.IsComObject(value))
        {
            try
            {
                Marshal.ReleaseComObject(value);
            }
            catch (InvalidComObjectException)
            {
                // Moniker/ROT RCW zaten serbest bırakılmışsa kapatmayı sürdür.
            }
        }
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

    [DllImport("ole32.dll", ExactSpelling = true)]
    private static extern int CreateBindCtx(uint reserved, out IBindCtx bindContext);
}
