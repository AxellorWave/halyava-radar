package org.halyavaradar.core.polling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class PollingScheduler {
    private final ScheduledThreadPoolExecutor pool;
    private final Clock clock;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private List<PollingTask> tasks;
    private Duration interval;
    private PollingTaskRunner runner;
    private List<ScheduledFuture<?>> futures;
    private boolean stopped;

    public PollingScheduler(ScheduledThreadPoolExecutor pool, Clock clock) {
        this.pool = pool;
        this.clock = clock;
    }

    public void start(List<PollingTask> tasks, int maxConcurrentTasks, Duration interval, PollingTaskRunner runner) {
        lock.writeLock().lock();
        try {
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
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void stop() {
        lock.writeLock().lock();
        try {
            stopped = true;
            for (ScheduledFuture<?> future : futures) {
                future.cancel(false);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void execute(int index) {
        lock.readLock().lock();
        try {
            if (stopped) {
                return;
            }
            Instant finishedAt = runner.run(tasks.get(index));
            long delay = Duration.between(clock.instant(), finishedAt.plus(interval)).toMillis();
            futures.set(index, pool.schedule(() -> execute(index), delay, TimeUnit.MILLISECONDS));
        } finally {
            lock.readLock().unlock();
        }
    }
}
