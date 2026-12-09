using System;
using System.IO;

namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// SolidWorks süreci içinde konsol çıktısı görünmediği için kritik olayları
/// kullanıcının yerel profilinde tutar. Loglama hatası eklentiyi düşürmez.
/// </summary>
internal static class AddInDiagnostics
{
    private static readonly object Sync = new object();
    private static readonly string LogPath = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "MEKOTEK",
        "AddIn",
        "mekotek-addin.log");

    public static void Info(string message)
    {
        Write("INFO", message, null);
    }

    public static void Error(string message, Exception? exception)
    {
        Write("ERROR", message, exception);
    }

    private static void Write(string level, string message, Exception? exception)
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(LogPath)!);
            string entry = $"{DateTimeOffset.Now:O} [{level}] {message}";
            if (exception is not null)
            {
                entry += Environment.NewLine + exception;
            }

            lock (Sync)
            {
                File.AppendAllText(LogPath, entry + Environment.NewLine);
            }
        }
        catch
        {
            // Loglama altyapısı eklenti işlevini bozmamalıdır.
        }
    }
}
