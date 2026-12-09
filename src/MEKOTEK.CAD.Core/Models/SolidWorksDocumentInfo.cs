namespace MEKOTEK.CAD.Core.Models;

public sealed class SolidWorksDocumentInfo
{
    public string FilePath { get; set; } = string.Empty;

    public string Title { get; set; } = string.Empty;

    public CadDocumentType DocumentType { get; set; }

    public string ConfigurationName { get; set; } = string.Empty;
}
