namespace MEKOTEK.CAD.Core.Models;

public sealed class OpenDocumentResult
{
    private OpenDocumentResult()
    {
    }

    public bool Success { get; private set; }

    public string Message { get; private set; } = string.Empty;

    public SolidWorksDocumentInfo? Document { get; private set; }

    /// <summary>SolidWorks swFileLoadError_e bit maskesi.</summary>
    public int LoadErrors { get; private set; }

    /// <summary>SolidWorks swFileLoadWarning_e bit maskesi.</summary>
    public int LoadWarnings { get; private set; }

    public int HResult { get; private set; }

    public bool HasLoadIssues => LoadErrors != 0 || LoadWarnings != 0;

    public static OpenDocumentResult Opened(
        SolidWorksDocumentInfo document,
        int loadErrors,
        int loadWarnings)
    {
        string message = loadErrors != 0 || loadWarnings != 0
            ? "Doküman açıldı; SolidWorks yükleme uyarıları veya eksik referans bilgisi var."
            : "Doküman SolidWorks 2025 içinde salt okunur açıldı.";

        return new OpenDocumentResult
        {
            Success = true,
            Message = message,
            Document = document,
            LoadErrors = loadErrors,
            LoadWarnings = loadWarnings
        };
    }

    public static OpenDocumentResult Failed(string message, int hResult = unchecked((int)0x80004005))
    {
        return new OpenDocumentResult
        {
            Success = false,
            Message = message,
            HResult = hResult
        };
    }
}
