using System;
using System.Collections.Concurrent;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;

namespace MEKOTEK.CAD.SolidWorks.Threading;

/// <summary>
/// SolidWorks COM erişimini tek bir STA iş parçacığında sıralar.
/// İşlem sırasında iptal edilen bir COM çağrısı zorla sonlandırılmaz; iptal yalnızca
/// henüz başlamamış kuyruk öğeleri için uygulanır. Bu, yarım kalmış COM işlemlerini
/// ve SolidWorks çökmesini önlemek için bilinçli bir güvenlik sınırıdır.
/// </summary>
internal sealed class StaExecutor : IDisposable
{
    private readonly BlockingCollection<IWorkItem> _queue = new BlockingCollection<IWorkItem>();
    private readonly Thread _thread;
    private readonly TaskCompletionSource<bool> _ready =
        new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);

    private int _disposeRequested;

    public StaExecutor(string threadName)
    {
        _thread = new Thread(Run)
        {
            IsBackground = true,
            Name = threadName
        };

        try
        {
            _thread.SetApartmentState(ApartmentState.STA);
            _thread.Start();
            _ready.Task.GetAwaiter().GetResult();
        }
        catch
        {
            _queue.Dispose();
            throw;
        }
    }

    public bool HasStopped => !_thread.IsAlive;

    public Task InvokeAsync(Action operation, CancellationToken cancellationToken = default)
    {
        if (operation is null)
        {
            throw new ArgumentNullException(nameof(operation));
        }

        return InvokeAsync<object?>(() =>
        {
            operation();
            return null;
        }, cancellationToken);
    }

    public Task<T> InvokeAsync<T>(Func<T> operation, CancellationToken cancellationToken = default)
    {
        if (operation is null)
        {
            throw new ArgumentNullException(nameof(operation));
        }

        var completion = new TaskCompletionSource<T>(TaskCreationOptions.RunContinuationsAsynchronously);
        if (cancellationToken.IsCancellationRequested)
        {
            completion.TrySetCanceled(cancellationToken);
            return completion.Task;
        }

        var item = new WorkItem<T>(operation, completion);
        item.RegisterCancellation(cancellationToken);

        try
        {
            _queue.Add(item);
        }
        catch (InvalidOperationException)
        {
            item.Dispose();
            completion.TrySetCanceled();
        }

        return completion.Task;
    }

    private void Run()
    {
        _ready.TrySetResult(true);

        while (!_queue.IsAddingCompleted || _queue.Count > 0)
        {
            if (_queue.TryTake(out IWorkItem? item, 50))
            {
                Execute(item);
            }

            PumpWindowsMessages();
        }
    }

    private static void Execute(IWorkItem item)
    {
        try
        {
            item.TryExecute();
        }
        finally
        {
            item.Dispose();
        }
    }

    private static void PumpWindowsMessages()
    {
        while (NativeMethods.PeekMessage(out NativeMethods.Msg message, IntPtr.Zero, 0, 0, NativeMethods.PM_REMOVE))
        {
            NativeMethods.TranslateMessage(ref message);
            NativeMethods.DispatchMessage(ref message);
        }
    }

    public void Dispose()
    {
        if (Interlocked.Exchange(ref _disposeRequested, 1) != 0)
        {
            return;
        }

        _queue.CompleteAdding();

        if (Thread.CurrentThread != _thread)
        {
            // Askıda kalan bir COM çağrısında UI iş parçacığını sonsuza kadar bloklamayın.
            // Thread arka plandadır; process sonlandığında işletim sistemi onu temizler.
            _ = _thread.Join(TimeSpan.FromSeconds(5));
        }

        // Kuyruk boşalana kadar disposallemeden hemen sonra serbest bırakmayın; WorkItem
        // nesneleri kendi CancellationTokenRegistration nesnelerini serbest bırakır.
        GC.SuppressFinalize(this);
    }

    private interface IWorkItem : IDisposable
    {
        bool TryExecute();
    }

    private sealed class WorkItem<T> : IWorkItem
    {
        private readonly Func<T> _operation;
        private readonly TaskCompletionSource<T> _completion;
        private CancellationTokenRegistration _registration;
        private int _started;

        public WorkItem(Func<T> operation, TaskCompletionSource<T> completion)
        {
            _operation = operation;
            _completion = completion;
        }

        public void RegisterCancellation(CancellationToken cancellationToken)
        {
            if (!cancellationToken.CanBeCanceled)
            {
                return;
            }

            _registration = cancellationToken.Register(() =>
            {
                if (!_completion.Task.IsCompleted && Interlocked.CompareExchange(ref _started, 1, 0) == 0)
                {
                    _completion.TrySetCanceled();
                }
            });
        }

        public bool TryExecute()
        {
            if (_completion.Task.IsCompleted || Interlocked.CompareExchange(ref _started, 1, 0) != 0)
            {
                return false;
            }

            try
            {
                _completion.TrySetResult(_operation());
            }
            catch (Exception exception)
            {
                _completion.TrySetException(exception);
            }

            return true;
        }

        public void Dispose()
        {
            _registration.Dispose();
        }
    }

    private static class NativeMethods
    {
        public const uint PM_REMOVE = 0x0001;

        [StructLayout(LayoutKind.Sequential)]
        public struct Msg
        {
            public IntPtr Hwnd;
            public uint Message;
            public UIntPtr WParam;
            public UIntPtr LParam;
            public uint Time;
            public NativePoint Point;
        }

        [StructLayout(LayoutKind.Sequential)]
        public struct NativePoint
        {
            public int X;
            public int Y;
        }

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        [return: MarshalAs(UnmanagedType.Bool)]
        public static extern bool PeekMessage(out Msg message, IntPtr hWnd, uint min, uint max, uint remove);

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        [return: MarshalAs(UnmanagedType.Bool)]
        public static extern bool TranslateMessage(ref Msg message);

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        [return: MarshalAs(UnmanagedType.SysInt)]
        public static extern IntPtr DispatchMessage(ref Msg message);
    }
}
