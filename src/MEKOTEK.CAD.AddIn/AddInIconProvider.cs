using System;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Globalization;
using System.IO;
using System.Windows.Forms;

namespace MEKOTEK.CAD.AddIn;

/// <summary>
/// CommandManager ve Task Pane için gerekli BMP simgelerini çalışma zamanında
/// üretir. Böylece kurulum paketine binary ikon bağımlılığı eklenmez.
/// </summary>
internal static class AddInIconProvider
{
    private static readonly int[] IconSizes = { 20, 32, 40, 64, 96, 128 };
    private static readonly Color MekotekYellow = Color.FromArgb(255, 226, 36, 36);
    private static readonly Color MekotekDark = Color.FromArgb(35, 43, 51);

    public static string[] CreateMainIcons()
    {
        var paths = new string[IconSizes.Length];
        for (int index = 0; index < IconSizes.Length; index++)
        {
            int size = IconSizes[index];
            paths[index] = CreateIcon($"main-{size}.bmp", size, size, new[] { "M" });
        }

        return paths;
    }

    public static string[] CreateCommandIconStrips()
    {
        var paths = new string[IconSizes.Length];
        for (int index = 0; index < IconSizes.Length; index++)
        {
            int size = IconSizes[index];
            paths[index] = CreateIcon($"commands-{size}.bmp", size * 3, size, new[] { "M", "D", "X" });
        }

        return paths;
    }

    public static string CreateTaskPaneIcon()
    {
        return CreateIcon("taskpane.bmp", 20, 20, new[] { "M" });
    }

    private static string CreateIcon(string fileName, int width, int height, string[] labels)
    {
        string directory = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "MEKOTEK",
            "AddIn",
            "icons",
            Process.GetCurrentProcess().Id.ToString(CultureInfo.InvariantCulture));

        Directory.CreateDirectory(directory);
        string path = Path.Combine(directory, fileName);

        using var bitmap = new Bitmap(width, height);
        using var graphics = Graphics.FromImage(bitmap);
        graphics.Clear(MekotekYellow);

        int cellWidth = width / labels.Length;
        using var font = new Font("Segoe UI", Math.Max(8, height * 0.48f), FontStyle.Bold, GraphicsUnit.Pixel);
        for (int index = 0; index < labels.Length; index++)
        {
            Rectangle cell = new Rectangle(index * cellWidth, 0, cellWidth, height);
            if (index % 2 == 1)
            {
                using var alternateBrush = new SolidBrush(MekotekDark);
                graphics.FillRectangle(alternateBrush, cell);
            }

            Color textColor = index % 2 == 1 ? Color.White : MekotekDark;
            TextRenderer.DrawText(
                graphics,
                labels[index],
                font,
                cell,
                textColor,
                TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
        }

        bitmap.Save(path, ImageFormat.Bmp);
        return path;
    }
}
