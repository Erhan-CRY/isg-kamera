using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.Runtime.InteropServices;
using MEKOTEK.CAD.Core.Errors;
using MEKOTEK.CAD.Core.Models;
using SolidWorks.Interop.sldworks;

namespace MEKOTEK.CAD.SolidWorks.Com;

internal delegate object? ActiveObjectResolver(string progId, out int hResult);

internal delegate object? ProcessMonikerResolver(int processId);

internal delegate string RevisionNumberReader(object application);

/// <summary>
/// SolidWorks 2025 oturumunu birden fazla COM kaydı üzerinden bulur. Sürüme özel
/// ProgID, genel ProgID ve SolidWorks_PID_* ROT moniker'ları sırayla denenir.
/// Yalnızca RevisionNumber değeri 33.x olan aday kabul edilir; başka bir sürüm
/// veya doğrulanamayan aday asla kullanıcının oturumu olarak saklanmaz.
/// </summary>
internal sealed class ComApplicationFactory
{
    private const int MkEUnavailable = unchecked((int)0x800401E3);
    private const int ClassNotRegistered = unchecked((int)0x80040154);
    private const int TypeElementNotFound = unchecked((int)0x8002802B);
    private const int EFail = unchecked((int)0x80004005);

    private readonly ActiveObjectResolver _resolveActiveObject;
    private readonly Func<int[]> _getSolidWorksProcessIds;
    private readonly ProcessMonikerResolver _bindProcessMoniker;
    private readonly RevisionNumberReader _readRevisionNumber;
    private readonly Action<object?> _release;

    public ComApplicationFactory()
        : this(
            NativeCom.GetActiveObject,
            GetSolidWorksProcessIds,
            processId => NativeCom.GetRunningObjectByDisplayName(
                "SolidWorks_PID_" + processId.ToString(CultureInfo.InvariantCulture)),
            ReadRevisionNumber,
            ComLifetime.Release)
    {
    }

    internal ComApplicationFactory(
        ActiveObjectResolver resolveActiveObject,
        Func<int[]> getSolidWorksProcessIds,
        ProcessMonikerResolver bindProcessMoniker,
        RevisionNumberReader readRevisionNumber,
        Action<object?> release)
    {
        _resolveActiveObject = resolveActiveObject ?? throw new ArgumentNullException(nameof(resolveActiveObject));
        _getSolidWorksProcessIds = getSolidWorksProcessIds ?? throw new ArgumentNullException(nameof(getSolidWorksProcessIds));
        _bindProcessMoniker = bindProcessMoniker ?? throw new ArgumentNullException(nameof(bindProcessMoniker));
        _readRevisionNumber = readRevisionNumber ?? throw new ArgumentNullException(nameof(readRevisionNumber));
        _release = release ?? throw new ArgumentNullException(nameof(release));
    }

    public object? TryAttachToActive2025Session()
    {
        var failures = new List<string>();
        bool candidateWasFound = false;
        bool blockingLookupFailure = false;
        int failureHResult = EFail;

        object? candidate = TryResolveProgId(
            SolidWorksVersion.VersionSpecificProgId,
            failures,
            ref candidateWasFound,
            ref blockingLookupFailure,
            ref failureHResult);
        if (candidate is not null)
        {
            return candidate;
        }

        candidate = TryResolveProgId(
            "SldWorks.Application",
            failures,
            ref candidateWasFound,
            ref blockingLookupFailure,
            ref failureHResult);
        if (candidate is not null)
        {
            return candidate;
        }

        int[] processIds;
        try
        {
            processIds = _getSolidWorksProcessIds();
        }
        catch
        {
            processIds = Array.Empty<int>();
        }

        bool solidWorksProcessWasFound = processIds.Length > 0;

        foreach (int processId in processIds)
        {
            string monikerName = "SolidWorks_PID_" + processId.ToString(CultureInfo.InvariantCulture);
            object? monikerCandidate = null;
            bool accepted = false;

            try
            {
                monikerCandidate = _bindProcessMoniker(processId);
                if (monikerCandidate is null)
                {
                    RecordLookupFailure(
                        monikerName,
                        MkEUnavailable,
                        "ROT moniker'ı null döndü.",
                        failures,
                        ref blockingLookupFailure,
                        ref failureHResult);
                }
            }
            catch (Exception exception)
            {
                RecordLookupFailure(
                    monikerName,
                    exception.HResult,
                    exception.Message,
                    failures,
                    ref blockingLookupFailure,
                    ref failureHResult);
            }

            if (monikerCandidate is not null)
            {
                monikerCandidate = TryValidateCandidate(
                    monikerCandidate,
                    monikerName,
                    failures,
                    ref candidateWasFound,
                    ref failureHResult,
                    out accepted);

                if (accepted)
                {
                    return monikerCandidate;
                }
            }
        }

        if (candidateWasFound || blockingLookupFailure || solidWorksProcessWasFound)
        {
            throw new SolidWorksOperationException(
                "Etkin SolidWorks 2025 oturumu bulundu fakat doğrulanamadı. " +
                string.Join(" | ", failures) +
                " SolidWorks ve MEKOTEK'un aynı Windows kullanıcısı ve aynı yönetici düzeyinde çalıştığından emin olun.",
                failureHResult);
        }

        return null;
    }

    public object Create2025Session()
    {
        object? candidate = NativeCom.CreateInstance(SolidWorksVersion.VersionSpecificProgId, out int hResult);
        if (hResult < 0)
        {
            string detail = hResult == ClassNotRegistered
                ? "SolidWorks 2025 COM kaydı bulunamadı. SldWorks.Application.33 ProgID kaydını doğrulayın."
                : "SolidWorks 2025 COM sunucusu başlatılamadı.";

            throw new SolidWorksOperationException(detail + " " + DescribeHResult(hResult), hResult);
        }

        return candidate ?? throw new SolidWorksOperationException(
            "SolidWorks 2025 COM nesnesi oluşturulmadı.",
            hResult == 0 ? EFail : hResult);
    }

    private object? TryResolveProgId(
        string progId,
        List<string> failures,
        ref bool candidateWasFound,
        ref bool blockingLookupFailure,
        ref int failureHResult)
    {
        object? candidate;
        int hResult;

        try
        {
            candidate = _resolveActiveObject(progId, out hResult);
        }
        catch (Exception exception)
        {
            RecordLookupFailure(progId, exception.HResult, exception.Message, failures, ref blockingLookupFailure, ref failureHResult);
            return null;
        }

        if (hResult < 0)
        {
            RecordLookupFailure(progId, hResult, null, failures, ref blockingLookupFailure, ref failureHResult);
            return null;
        }

        if (candidate is null)
        {
            RecordLookupFailure(progId, EFail, "COM sorgusu S_OK döndürdü ancak nesne null.", failures, ref blockingLookupFailure, ref failureHResult);
            return null;
        }

        return TryValidateCandidate(candidate, progId, failures, ref candidateWasFound, ref failureHResult, out _);
    }

    private object? TryValidateCandidate(
        object candidate,
        string source,
        List<string> failures,
        ref bool candidateWasFound,
        ref int failureHResult,
        out bool accepted)
    {
        candidateWasFound = true;
        accepted = false;

        try
        {
            string revisionNumber = _readRevisionNumber(candidate) ?? string.Empty;
            if (SolidWorksVersion.TryGetMajorVersion(revisionNumber, out int majorVersion)
                && majorVersion == SolidWorksVersion.Expected2025MajorVersion)
            {
                accepted = true;
                return candidate;
            }

            failures.Add($"{source}: RevisionNumber={revisionNumber}; beklenen ana sürüm=33.");
            failureHResult = EFail;
        }
        catch (Exception exception)
        {
            int hResult = exception.HResult == 0 ? EFail : exception.HResult;
            failures.Add($"{source}: RevisionNumber çağrılamadı. {DescribeHResult(hResult)} {exception.Message}");
            failureHResult = hResult;
        }

        _release(candidate);
        return null;
    }

    private static void RecordLookupFailure(
        string source,
        int hResult,
        string? exceptionMessage,
        List<string> failures,
        ref bool blockingLookupFailure,
        ref int failureHResult)
    {
        int normalizedHResult = hResult == 0 ? EFail : hResult;
        string detail = string.IsNullOrWhiteSpace(exceptionMessage)
            ? DescribeHResult(normalizedHResult)
            : DescribeHResult(normalizedHResult) + " " + exceptionMessage;

        failures.Add(source + ": " + detail);

        if (!IsUnavailable(normalizedHResult))
        {
            blockingLookupFailure = true;
            failureHResult = normalizedHResult;
        }
    }

    private static bool IsUnavailable(int hResult)
    {
        return hResult == MkEUnavailable
               || hResult == ClassNotRegistered
               || hResult == TypeElementNotFound;
    }

    private static string DescribeHResult(int hResult)
    {
        string explanation = hResult switch
        {
            MkEUnavailable => "SolidWorks ROT tablosunda etkin nesne yok.",
            ClassNotRegistered => "ProgID/COM sınıfı kayıtlı değil.",
            TypeElementNotFound => "COM type-library öğesi bulunamadı; SOLIDWORKS 2025 PIA/COM kaydı doğrulanmalı.",
            unchecked((int)0x80010001) => "SolidWorks meşgul veya çağrı reddedildi.",
            unchecked((int)0x80070005) => "COM erişimi reddedildi; yönetici düzeyini kontrol edin.",
            _ => "Bilinmeyen COM hatası."
        };

        return $"HRESULT=0x{hResult:X8} ({explanation})";
    }

    private static string ReadRevisionNumber(object application)
    {
        // SolidWorks'ün bazı kurulumlarında IDispatch type-library lookup 0x8002802B
        // döndürür. PIA arayüzü ISldWorks metodunu vtable üzerinden çağırır ve
        // yerelleştirilmiş/eksik type-library kayıtlarına bağlı değildir.
        ISldWorks comApplication = (ISldWorks)application;
        return comApplication.RevisionNumber() ?? string.Empty;
    }

    private static int[] GetSolidWorksProcessIds()
    {
        Process[] processes = Process.GetProcessesByName("SLDWORKS");
        try
        {
            var processIds = new int[processes.Length];
            for (int index = 0; index < processes.Length; index++)
            {
                processIds[index] = processes[index].Id;
            }

            return processIds;
        }
        finally
        {
            foreach (Process process in processes)
            {
                process.Dispose();
            }
        }
    }
}
