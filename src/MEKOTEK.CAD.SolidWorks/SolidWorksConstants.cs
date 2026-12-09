namespace MEKOTEK.CAD.SolidWorks;

/// <summary>
/// SolidWorks 2025 API sabitleri. Büyük bir interop derlemesi bağımlılığı olmadan
/// late-bound COM çağrıları için yalnızca kullanılan değerler burada tutulur.
/// Değerlerin kaynağı: SOLIDWORKS 2025 API Help, swOpenDocOptions_e ve swDocTypes_e.
/// </summary>
internal static class SolidWorksConstants
{
    public const int SwDocNone = 0;
    public const int SwDocPart = 1;
    public const int SwDocAssembly = 2;
    public const int SwDocDrawing = 3;

    public const int SwOpenDocOptionsSilent = 1;
    public const int SwOpenDocOptionsReadOnly = 2;
    public const int SwOpenDocOptionsReadOnlySilent =
        SwOpenDocOptionsSilent | SwOpenDocOptionsReadOnly;
}
