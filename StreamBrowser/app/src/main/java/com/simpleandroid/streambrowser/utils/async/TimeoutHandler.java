package com.simpleandroid.streambrowser.utils.async;

import java.util.Iterator;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Cancels background tasks that run longer than their timeout.
 * The list is thread safe: tasks are added from many threads while the scheduler removes finished ones.
 */
public class TimeoutHandler {

    private static final long INTERVAL_MS = 1000L;

    private static final CopyOnWriteArrayList<Execution> EXECUTIONS = new CopyOnWriteArrayList<>();

    private static ScheduledExecutorService scheduler;

    public static synchronized void startTimeoutScheduler() {
        if (scheduler != null) return;

        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "TimeoutHandler");
            thread.setDaemon(true);
            return thread;
        });

        scheduler.scheduleAtFixedRate(() -> {
            try {
                long now = System.currentTimeMillis();
                for (Execution execution : EXECUTIONS) {
                    if (execution.getFuture().isDone()) {
                        EXECUTIONS.remove(execution);
                    } else if (now > execution.getDeadline()) {
                        execution.getFuture().cancel(true);
                        EXECUTIONS.remove(execution);
                    }
                }
            } catch (Throwable throwable) {
                //never let the scheduler die
            }
        }, INTERVAL_MS, INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public static void add(Future<?> future, long timeoutMs) {
        startTimeoutScheduler();
        EXECUTIONS.add(new Execution(future, System.currentTimeMillis() + timeoutMs));
    }

}
