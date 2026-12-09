using System;
using System.Globalization;

namespace MEKOTEK.CAD.Core.Models;

/// <summary>
/// SolidWorks 2025 API sürüm kimliği: RevisionNumber 33.x biçimindedir.
/// SolidWorks 2024 = 32.x, SolidWorks 2026 = 34.x olduğu için yalnızca
/// ProgID'yi kontrol etmek yeterli değildir; çalışan sürüm de doğrulanır.
/// </summary>
public static class SolidWorksVersion
{
    public const int Expected2025MajorVersion = 33;
    public const string VersionSpecificProgId = "SldWorks.Application.33";

    public static bool TryGetMajorVersion(string? revisionNumber, out int majorVersion)
    {
        majorVersion = 0;
        if (string.IsNullOrWhiteSpace(revisionNumber))
        {
            return false;
        }

        string firstSegment = revisionNumber!.Trim().Split('.')[0].Trim();
        return int.TryParse(firstSegment, NumberStyles.None, CultureInfo.InvariantCulture, out majorVersion)
               && majorVersion > 0;
    }
}
