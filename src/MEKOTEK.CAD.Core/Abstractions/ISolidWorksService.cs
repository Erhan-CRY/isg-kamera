using System;
using System.Threading;
using System.Threading.Tasks;
using MEKOTEK.CAD.Core.Models;

namespace MEKOTEK.CAD.Core.Abstractions;

/// <summary>
/// Standalone ve add-in modlarının kullanacağı SolidWorks hizmet sözleşmesi.
/// Arayüz katmanı SolidWorks COM tiplerine doğrudan bağımlı olmamalıdır.
/// </summary>
public interface ISolidWorksService : IDisposable
{
    bool IsConnected { get; }

    SolidWorksConnectionState State { get; }

    /// <summary>
    /// Önce SolidWorks 2025'e ait etkin oturumu bulmayı, sonra gerekirse yeni bir
    /// 2025 oturumu başlatmayı dener. Diğer sürümler kabul edilmez.
    /// </summary>
    Task<SolidWorksConnectionResult> ConnectAsync(CancellationToken cancellationToken = default);

    /// <summary>
    /// Add-in gibi bir host tarafından verilen mevcut COM uygulama nesnesini kullanır.
    /// Nesnenin sahipliği hostta kalır; servis bunu serbest bırakmaz.
    /// </summary>
    Task<SolidWorksConnectionResult> AttachAsync(object comApplication, CancellationToken cancellationToken = default);

    /// <summary>
    /// Hizmetin tuttuğu COM referansını serbest bırakır. SolidWorks oturumunu kapatmaz.
    /// </summary>
    Task DisconnectAsync(CancellationToken cancellationToken = default);

    /// <summary>
    /// Yalnızca bu hizmet tarafından başlatılmış, kullanıcı kontrolünde olmayan oturumu kapatır.
    /// Kullanıcının mevcut oturumu asla kapatmaz.
    /// </summary>
    Task ShutdownOwnedSessionAsync(CancellationToken cancellationToken = default);

    /// <summary>
    /// Dosyayı salt okunur ve sessiz açıp doküman kimliğini okur. Açılan dokümanın
    /// kapatılması çağıran işlem sorumluluğundadır; mevcut kullanıcı dokümanları kapatılmaz.
    /// </summary>
    Task<OpenDocumentResult> OpenDocumentAsync(
        string filePath,
        string? configurationName = null,
        CancellationToken cancellationToken = default);

    Task<SolidWorksDocumentInfo?> GetActiveDocumentAsync(CancellationToken cancellationToken = default);
}
