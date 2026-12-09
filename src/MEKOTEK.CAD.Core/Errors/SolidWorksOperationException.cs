using System;

namespace MEKOTEK.CAD.Core.Errors;

public sealed class SolidWorksOperationException : Exception
{
    public SolidWorksOperationException(string message, Exception innerException)
        : base(message, innerException)
    {
        HResult = innerException.HResult;
    }

    public SolidWorksOperationException(string message, int hResult = unchecked((int)0x80004005))
        : base(message)
    {
        HResult = hResult;
    }

}
