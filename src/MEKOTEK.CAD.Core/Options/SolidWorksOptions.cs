using System;

namespace MEKOTEK.CAD.Core.Options;

public enum SolidWorksStartupMode
{
    /// <summary>Yalnızca mevcut SolidWorks 2025 oturumuna bağlan.</summary>
    AttachOnly = 0,

    /// <summary>Mevcut oturum yoksa bu hizmetin sahibi olduğu yeni bir oturum başlat.</summary>
    AttachOrStart = 1,

    /// <summary>Mevcut oturumu kullanmadan yeni bir oturum başlat.</summary>
    StartNew = 2
}

public sealed class SolidWorksOptions
{
    public SolidWorksStartupMode StartupMode { get; set; } = SolidWorksStartupMode.AttachOrStart;

    /// <summary>
    /// Yalnızca hizmetin başlattığı oturum için geçerlidir. Mevcut kullanıcı
    /// oturumunun Visible veya UserControl ayarı asla değiştirilmez.
    /// </summary>
    public bool ShowSessionWhenStarted { get; set; }

    public void Validate()
    {
        if (!Enum.IsDefined(typeof(SolidWorksStartupMode), StartupMode))
        {
            throw new ArgumentOutOfRangeException(nameof(StartupMode), "Geçersiz SolidWorks başlatma modu.");
        }
    }
}
