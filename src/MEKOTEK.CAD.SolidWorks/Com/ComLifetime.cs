using System;
using System.Runtime.InteropServices;

namespace MEKOTEK.CAD.SolidWorks.Com;

internal static class ComLifetime
{
    /// <summary>
    /// Yalnızca bu katmanda edinilen ara COM RCW referanslarını serbest bırakır.
    /// Application nesnesi için sahiplik kontrolü SolidWorksService içinde ayrıca yapılır.
    /// </summary>
    public static void Release(object? comObject)
    {
        if (comObject is null || !Marshal.IsComObject(comObject))
        {
            return;
        }

        try
        {
            _ = Marshal.FinalReleaseComObject(comObject);
        }
        catch (COMException)
        {
            // Nesne zaten sunucu tarafından kapatılmışsa serbest bırakma başarısız olabilir.
            // Orijinal SolidWorks işlem hatasını bu temizlik hatasıyla gizlemeyiz.
        }
        catch (InvalidComObjectException)
        {
            // RCW zaten ayırt edilmiş durumdadır.
        }
    }
}
