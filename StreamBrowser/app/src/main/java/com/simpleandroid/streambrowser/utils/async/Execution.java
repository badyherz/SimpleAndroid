package com.simpleandroid.streambrowser.utils.async;

import java.util.concurrent.Future;

public class Execution {

    private final Future<?> future;

    private final long deadline;

    public Execution(Future<?> future, long deadline) {
        this.future = future;
        this.deadline = deadline;
    }

    public Future<?> getFuture() {
        return future;
    }

    /** Time in milliseconds (System.currentTimeMillis) after which the task is cancelled. */
    public long getDeadline() {
        return deadline;
    }

}
