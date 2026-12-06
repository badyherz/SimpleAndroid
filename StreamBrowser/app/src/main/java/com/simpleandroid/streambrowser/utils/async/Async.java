package com.simpleandroid.streambrowser.utils.async;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.simpleandroid.streambrowser.utils.AppUtils;

/**
 * Runs work on a background thread and hands the result back on the main thread.
 * <p>
 * Database writes use {@link #executeDb}: one single thread, so writes happen in the order they were requested
 * (a delete requested before an insert can no longer overtake it).
 */
public class Async {

    private static final ExecutorService THREAD_POOL = Executors.newCachedThreadPool();

    private static final ExecutorService DB_THREAD = Executors.newSingleThreadExecutor();

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static <T> Future<?> submit(ExecutorService executor, Supplier<T> async, Consumer<T> sync) {
        return executor.submit(() -> {
            T result;
            try {
                result = async.get();
            } catch (Throwable throwable) {
                AppUtils.log("Async task failed", throwable);
                return;
            }
            if (sync != null) {
                MAIN_HANDLER.post(() -> {
                    try {
                        sync.accept(result);
                    } catch (Throwable throwable) {
                        AppUtils.log("Async callback failed", throwable);
                    }
                });
            }
        });
    }

    /** Runs {@code async} in the background and {@code sync} with its result on the main thread. */
    public static <T> void execute(Supplier<T> async, Consumer<T> sync, long timeoutMs) {
        Future<?> future = submit(THREAD_POOL, async, sync);
        if (timeoutMs > 0) {
            TimeoutHandler.add(future, timeoutMs);
        }
    }

    public static <T> void execute(Supplier<T> async, Consumer<T> sync) {
        execute(async, sync, 0);
    }

    public static void execute(Runnable async) {
        THREAD_POOL.execute(() -> {
            try {
                async.run();
            } catch (Throwable throwable) {
                AppUtils.log("Async task failed", throwable);
            }
        });
    }

    /** Like {@link #execute(Supplier, Consumer)} but on the single database thread. */
    public static <T> void executeDb(Supplier<T> async, Consumer<T> sync) {
        submit(DB_THREAD, async, sync);
    }

    public static void executeDb(Runnable async) {
        DB_THREAD.execute(() -> {
            try {
                async.run();
            } catch (Throwable throwable) {
                AppUtils.log("Database task failed", throwable);
            }
        });
    }

    public static void executeOnMainThread(Runnable runnable) {
        MAIN_HANDLER.post(runnable);
    }

    public static void executeOnMainThread(Runnable runnable, long delayMs) {
        MAIN_HANDLER.postDelayed(runnable, delayMs);
    }

}
