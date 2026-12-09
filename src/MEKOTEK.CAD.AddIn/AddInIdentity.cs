namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// COM kimliği sürümler arasında sabit tutulur. Değiştirilmesi yeni bir eklenti
/// kimliği oluşturur ve mevcut kurulumların güncellemesini bozar.
/// </summary>
public static class AddInIdentity
{
    public const string Clsid = "93133D25-4E79-4500-8444-0FCA5BA51CD1";
    public const string ProgId = "MEKOTEK.CAD.AddIn";
    public const string Title = "MEKOTEK CAD AUTOMATION";
    public const string Description = "SolidWorks 2025 için MEKOTEK CAD otomasyon paneli";
    public const int CommandGroupId = 55001;
}
