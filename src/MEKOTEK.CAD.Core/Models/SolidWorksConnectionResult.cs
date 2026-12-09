using System;

namespace MEKOTEK.CAD.Core.Models;

public sealed class SolidWorksConnectionResult
{
    private SolidWorksConnectionResult()
    {
    }

    public bool Success { get; private set; }

    public string Message { get; private set; } = string.Empty;

    public SolidWorksSessionSource Source { get; private set; }

    public string RevisionNumber { get; private set; } = string.Empty;

    public int MajorVersion { get; private set; }

    public int HResult { get; private set; }

    public DateTimeOffset ConnectedAtUtc { get; private set; }

    public static SolidWorksConnectionResult Connected(
        SolidWorksSessionSource source,
        string revisionNumber,
        int majorVersion,
        string message)
    {
        return new SolidWorksConnectionResult
        {
            Success = true,
            Source = source,
            RevisionNumber = revisionNumber,
            MajorVersion = majorVersion,
            Message = message,
            ConnectedAtUtc = DateTimeOffset.UtcNow
        };
    }

    public static SolidWorksConnectionResult Failed(string message, int hResult = unchecked((int)0x80004005))
    {
        return new SolidWorksConnectionResult
        {
            Success = false,
            Source = SolidWorksSessionSource.None,
            Message = message,
            HResult = hResult
        };
    }
}
