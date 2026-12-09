using System;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using MEKOTEK.CAD.SolidWorks.Threading;
using Xunit;

namespace MEKOTEK.CAD.Tests.SolidWorks;

public sealed class StaExecutorTests
{
    [Fact]
    public async Task Work_runs_on_one_background_STA_thread()
    {
        using var executor = new StaExecutor("MEKOTEK test STA");
        int callerThreadId = Thread.CurrentThread.ManagedThreadId;

        (int ThreadId, ApartmentState Apartment, bool IsBackground) result = await executor.InvokeAsync(() =>
            (Thread.CurrentThread.ManagedThreadId, Thread.CurrentThread.GetApartmentState(), Thread.CurrentThread.IsBackground));

        Assert.NotEqual(callerThreadId, result.ThreadId);
        Assert.Equal(ApartmentState.STA, result.Apartment);
        Assert.True(result.IsBackground);
    }

    [Fact]
    public async Task Queued_work_is_executed_sequentially()
    {
        using var executor = new StaExecutor("MEKOTEK test STA");
        int sequence = 0;

        Task<int>[] tasks = Enumerable.Range(0, 100)
            .Select(_ => executor.InvokeAsync(() => Interlocked.Increment(ref sequence)))
            .ToArray();

        int[] results = await Task.WhenAll(tasks);

        Assert.Equal(Enumerable.Range(1, 100), results);
    }

    [Fact]
    public async Task Operation_exception_is_returned_to_caller()
    {
        using var executor = new StaExecutor("MEKOTEK test STA");

        InvalidOperationException exception = await Assert.ThrowsAsync<InvalidOperationException>(() =>
            executor.InvokeAsync<int>(() => throw new InvalidOperationException("Beklenen test hatası.")));

        Assert.Equal("Beklenen test hatası.", exception.Message);
    }

    [Fact]
    public async Task Pre_cancelled_work_never_executes()
    {
        using var executor = new StaExecutor("MEKOTEK test STA");
        using var cancellation = new CancellationTokenSource();
        bool executed = false;
        cancellation.Cancel();

        await Assert.ThrowsAnyAsync<OperationCanceledException>(() =>
            executor.InvokeAsync(() =>
            {
                executed = true;
                return 1;
            }, cancellation.Token));

        Assert.False(executed);
    }

    [Fact]
    public async Task Dispose_drains_already_queued_work()
    {
        var executor = new StaExecutor("MEKOTEK test STA");
        Task<int> task = executor.InvokeAsync(() => 42);

        executor.Dispose();

        Assert.Equal(42, await task);
    }
}
