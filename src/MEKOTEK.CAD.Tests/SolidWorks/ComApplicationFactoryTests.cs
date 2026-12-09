using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using MEKOTEK.CAD.Core.Errors;
using MEKOTEK.CAD.Core.Models;
using MEKOTEK.CAD.SolidWorks.Com;
using Xunit;

namespace MEKOTEK.CAD.Tests.SolidWorks;

public sealed class ComApplicationFactoryTests
{
    private const int MkEUnavailable = unchecked((int)0x800401E3);
    private const int ClassNotRegistered = unchecked((int)0x80040154);
    private const int TypeElementNotFound = unchecked((int)0x8002802B);
    private const int CallRejected = unchecked((int)0x80010001);
    private const int AccessDenied = unchecked((int)0x80070005);
    private const int EFail = unchecked((int)0x80004005);

    [Fact]
    public void Type_element_not_found_on_version_specific_ProgID_falls_back_to_generic_2025_session()
    {
        var application = new object();
        var requestedProgIds = new List<string>();
        var released = new List<object?>();
        int processLookups = 0;

        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                requestedProgIds.Add(progId);
                if (progId == SolidWorksVersion.VersionSpecificProgId)
                {
                    hResult = TypeElementNotFound;
                    return null;
                }

                hResult = 0;
                return application;
            },
            () =>
            {
                processLookups++;
                return Array.Empty<int>();
            },
            _ => throw new InvalidOperationException("Genel ProgID başarılıysa süreç moniker'ı denenmemeli."),
            _ => "33.2.0",
            released.Add);

        object? result = factory.TryAttachToActive2025Session();

        Assert.Same(application, result);
        Assert.Equal(new[] { SolidWorksVersion.VersionSpecificProgId, "SldWorks.Application" }, requestedProgIds);
        Assert.Equal(0, processLookups);
        Assert.Empty(released);
    }

    [Fact]
    public void Process_monikers_skip_wrong_version_and_accept_revision_33()
    {
        var solidWorks2024 = new object();
        var solidWorks2025 = new object();
        var released = new List<object?>();

        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                hResult = MkEUnavailable;
                return null;
            },
            () => new[] { 101, 202 },
            processId => processId == 101 ? solidWorks2024 : solidWorks2025,
            application => ReferenceEquals(application, solidWorks2025) ? "33.0.0" : "32.0.0",
            released.Add);

        object? result = factory.TryAttachToActive2025Session();

        Assert.Same(solidWorks2025, result);
        Assert.Same(solidWorks2024, Assert.Single(released));
    }

    [Fact]
    public void Wrong_version_candidate_is_released_and_reported_instead_of_being_accepted()
    {
        var solidWorks2024 = new object();
        var released = new List<object?>();

        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                if (progId == SolidWorksVersion.VersionSpecificProgId)
                {
                    hResult = 0;
                    return solidWorks2024;
                }

                hResult = ClassNotRegistered;
                return null;
            },
            () => Array.Empty<int>(),
            _ => throw new InvalidOperationException("Süreç moniker'ı denenmemeli."),
            _ => "32.1.0",
            released.Add);

        SolidWorksOperationException exception = Assert.Throws<SolidWorksOperationException>(
            () => factory.TryAttachToActive2025Session());

        Assert.Equal(EFail, exception.HResult);
        Assert.Contains("RevisionNumber=32.1.0", exception.Message, StringComparison.Ordinal);
        Assert.Contains("33", exception.Message, StringComparison.Ordinal);
        Assert.Same(solidWorks2024, Assert.Single(released));
    }

    [Fact]
    public void RevisionNumber_TYPE_E_ELEMENTNOTFOUND_is_reported_and_candidate_is_released()
    {
        var application = new object();
        var released = new List<object?>();

        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                if (progId == SolidWorksVersion.VersionSpecificProgId)
                {
                    hResult = 0;
                    return application;
                }

                hResult = MkEUnavailable;
                return null;
            },
            () => Array.Empty<int>(),
            _ => throw new InvalidOperationException("Süreç moniker'ı denenmemeli."),
            _ => throw new COMException("Type-library öğesi bulunamadı.", TypeElementNotFound),
            released.Add);

        SolidWorksOperationException exception = Assert.Throws<SolidWorksOperationException>(
            () => factory.TryAttachToActive2025Session());

        Assert.Equal(TypeElementNotFound, exception.HResult);
        Assert.Contains("RevisionNumber", exception.Message, StringComparison.Ordinal);
        Assert.Contains("0x8002802B", exception.Message, StringComparison.OrdinalIgnoreCase);
        Assert.Same(application, Assert.Single(released));
    }

    [Fact]
    public void Unavailable_COM_lookups_return_null_without_throwing()
    {
        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                hResult = TypeElementNotFound;
                return null;
            },
            () => Array.Empty<int>(),
            _ => throw new InvalidOperationException("Süreç yokken moniker denenmemeli."),
            _ => throw new InvalidOperationException("Aday yokken RevisionNumber okunmamalı."),
            _ => throw new InvalidOperationException("Serbest bırakılacak aday yok."));

        Assert.Null(factory.TryAttachToActive2025Session());
    }

    [Fact]
    public void Blocking_lookup_error_is_reported_after_other_candidates_fail()
    {
        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                hResult = progId == SolidWorksVersion.VersionSpecificProgId
                    ? AccessDenied
                    : MkEUnavailable;
                return null;
            },
            () => Array.Empty<int>(),
            _ => throw new InvalidOperationException("Süreç moniker'ı denenmemeli."),
            _ => throw new InvalidOperationException("Aday yokken RevisionNumber okunmamalı."),
            _ => throw new InvalidOperationException("Serbest bırakılacak aday yok."));

        SolidWorksOperationException exception = Assert.Throws<SolidWorksOperationException>(
            () => factory.TryAttachToActive2025Session());

        Assert.Equal(AccessDenied, exception.HResult);
        Assert.Contains("0x80070005", exception.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public void Existing_process_with_unavailable_moniker_is_not_reported_as_no_session()
    {
        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                hResult = TypeElementNotFound;
                return null;
            },
            () => new[] { 101 },
            _ => throw new COMException("ROT moniker'ı bulunamadı.", TypeElementNotFound),
            _ => throw new InvalidOperationException("Aday yokken RevisionNumber okunmamalı."),
            _ => throw new InvalidOperationException("Serbest bırakılacak aday yok."));

        SolidWorksOperationException exception = Assert.Throws<SolidWorksOperationException>(
            () => factory.TryAttachToActive2025Session());

        Assert.Contains("SolidWorks_PID_101", exception.Message, StringComparison.Ordinal);
        Assert.Contains("0x8002802B", exception.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public void Failing_process_moniker_does_not_prevent_a_later_2025_candidate()
    {
        var solidWorks2025 = new object();

        var factory = new ComApplicationFactory(
            (string progId, out int hResult) =>
            {
                hResult = ClassNotRegistered;
                return null;
            },
            () => new[] { 101, 202 },
            processId => processId == 101
                ? throw new COMException("SolidWorks meşgul.", CallRejected)
                : solidWorks2025,
            _ => "33.5.0",
            _ => throw new InvalidOperationException("Kabul edilen aday serbest bırakılmamalı."));

        object? result = factory.TryAttachToActive2025Session();

        Assert.Same(solidWorks2025, result);
    }
}
