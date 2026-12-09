using System;
using System.Collections.Generic;
using System.IO;
using MEKOTEK.CAD.Core.Models;

namespace MEKOTEK.CAD.Core.Primitives;

public static class SupportedCadFiles
{
    private static readonly HashSet<string> Extensions = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
    {
        ".SLDPRT", ".SLDASM", ".SLDDRW",
        ".STEP", ".STP", ".IGES", ".IGS", ".X_T", ".X_B"
    };

    public static IReadOnlyCollection<string> SupportedExtensions => new[]
    {
        ".SLDPRT", ".SLDASM", ".SLDDRW", ".STEP", ".STP", ".IGES", ".IGS", ".X_T", ".X_B"
    };

    public static bool IsSupported(string? filePath)
    {
        if (string.IsNullOrWhiteSpace(filePath))
        {
            return false;
        }

        return Extensions.Contains(Path.GetExtension(filePath));
    }

    public static CadDocumentType GetDocumentType(string filePath)
    {
        if (!IsSupported(filePath))
        {
            throw new ArgumentOutOfRangeException(nameof(filePath), "Desteklenmeyen CAD dosyası uzantısı.");
        }

        switch (Path.GetExtension(filePath).ToUpperInvariant())
        {
            case ".SLDPRT":
                return CadDocumentType.Part;
            case ".SLDASM":
                return CadDocumentType.Assembly;
            case ".SLDDRW":
                return CadDocumentType.Drawing;
            default:
                return CadDocumentType.Imported;
        }
    }
}
