package org.halyavaradar.core.polling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class PollingScheduler {
    private final ScheduledThreadPoolExecutor pool;
    private final Clock clock;
    private List<PollingTask> tasks;
    private Duration interval;
    private PollingTaskRunner runner;
    private List<ScheduledFuture<?>> futures;
    private boolean stopped;
    private int running;

    public PollingScheduler(ScheduledThreadPoolExecutor pool, Clock clock) {
        this.pool = pool;
        this.clock = clock;
    }

    public synchronized void start(List<PollingTask> tasks, int maxConcurrentTasks, Duration interval,
                                   PollingTaskRunner runner) {
        pool.setCorePoolSize(maxConcurrentTasks);
        this.tasks = tasks;
        this.interval = interval;
        this.runner = runner;
        stopped = false;
        futures = new ArrayList<>();
        for (int i = 0; i < tasks.size(); i++) {
            int index = i;
            futures.add(pool.schedule(() -> execute(index), 0, TimeUnit.MILLISECONDS));
        }
    }

    public synchronized void stop() {
        stopped = true;
        while (running > 0) {
            try {
                wait();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        for (ScheduledFuture<?> future : futures) {
            future.cancel(false);
        }
    }

    private void execute(int index) {
        synchronized (this) {
            if (stopped) {
                return;
            }
            running++;
        }
        try {
            Instant finishedAt = runner.run(tasks.get(index));
            long delay = Duration.between(clock.instant(), finishedAt.plus(interval)).toMillis();
            synchronized (this) {
                futures.set(index, pool.schedule(() -> execute(index), delay, TimeUnit.MILLISECONDS));
            }
        } finally {
            synchronized (this) {
                running--;
                notifyAll();
            }
        }
    }
}
