package org.halyavaradar.core.polling;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PollingSchedulerTest {
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final List<PollingTask> TASKS = List.of(new PollingTask("test", Map.of("id", "1")),
            new PollingTask("test", Map.of("id", "2")), new PollingTask("test", Map.of("id", "3")));

    private final ScheduledThreadPoolExecutor pool = mock(ScheduledThreadPoolExecutor.class);
    private final PollingTaskRunner runner = mock(PollingTaskRunner.class);
    private final PollingScheduler scheduler = new PollingScheduler(pool, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void startSchedulesAllTasksImmediately() {
        scheduler.start(TASKS, 2, Duration.ofSeconds(10), runner);

        verify(pool).setCorePoolSize(2);
        verify(pool, times(3)).schedule(any(Runnable.class), eq(0L), eq(TimeUnit.MILLISECONDS));
        verifyNoInteractions(runner);
    }

    @ParameterizedTest
    @CsvSource({"10, 8000", "0, -2000"})
    void nextRunWaitsIntervalFromFinish(long intervalSeconds, long expectedDelay) {
        when(runner.run(TASKS.getFirst())).thenReturn(NOW.minusSeconds(2));
        scheduler.start(List.of(TASKS.getFirst()), 2, Duration.ofSeconds(intervalSeconds), runner);
        ArgumentCaptor<Runnable> firstRun = ArgumentCaptor.forClass(Runnable.class);
        verify(pool).schedule(firstRun.capture(), eq(0L), eq(TimeUnit.MILLISECONDS));

        firstRun.getValue().run();

        verify(runner).run(TASKS.getFirst());
        verify(pool).schedule(any(Runnable.class), eq(expectedDelay), eq(TimeUnit.MILLISECONDS));
    }

    @Test
    void stopCancelsAndPreventsNewRuns() {
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(pool).schedule(any(Runnable.class), eq(0L), eq(TimeUnit.MILLISECONDS));
        scheduler.start(List.of(TASKS.getFirst()), 2, Duration.ofSeconds(10), runner);
        ArgumentCaptor<Runnable> firstRun = ArgumentCaptor.forClass(Runnable.class);
        verify(pool).schedule(firstRun.capture(), eq(0L), eq(TimeUnit.MILLISECONDS));

        scheduler.stop();
        firstRun.getValue().run();

        verify(future).cancel(false);
        verifyNoInteractions(runner);
        verify(pool).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void interruptedStopKeepsFlag() {
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(pool).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
        when(runner.run(TASKS.getFirst())).thenAnswer(invocation -> {
            Thread.currentThread().interrupt();
            scheduler.stop();
            return NOW;
        });
        scheduler.start(List.of(TASKS.getFirst()), 1, Duration.ofSeconds(10), runner);
        ArgumentCaptor<Runnable> firstRun = ArgumentCaptor.forClass(Runnable.class);
        verify(pool).schedule(firstRun.capture(), eq(0L), eq(TimeUnit.MILLISECONDS));

        firstRun.getValue().run();

        assertTrue(Thread.interrupted());
        verify(future, never()).cancel(false);
    }

    @Test
    void runsAtMostNTasksConcurrently() throws Exception {
        CountDownLatch started = new CountDownLatch(TASKS.size());
        CountDownLatch release = new CountDownLatch(1);
        when(runner.run(any())).thenAnswer(invocation -> {
            started.countDown();
            release.await();
            return Instant.now();
        });
        try (ScheduledThreadPoolExecutor realPool = new ScheduledThreadPoolExecutor(1)) {
            PollingScheduler realScheduler = new PollingScheduler(realPool, Clock.systemUTC());
            realScheduler.start(TASKS, 2, Duration.ofHours(1), runner);
            try {
                assertFalse(started.await(200, TimeUnit.MILLISECONDS));
                assertEquals(1, started.getCount());
            } finally {
                release.countDown();
            }
            assertTrue(started.await(5, TimeUnit.SECONDS));
            realScheduler.stop();
        }
    }

    @Test
    void stopWaitsForRunningTask() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(runner.run(TASKS.getFirst())).thenAnswer(invocation -> {
            started.countDown();
            release.await();
            return Instant.now();
        });
        try (ScheduledThreadPoolExecutor realPool = new ScheduledThreadPoolExecutor(1)) {
            PollingScheduler realScheduler = new PollingScheduler(realPool, Clock.systemUTC());
            realScheduler.start(List.of(TASKS.getFirst()), 1, Duration.ZERO, runner);
            assertTrue(started.await(5, TimeUnit.SECONDS));
            Future<Void> stopping = CompletableFuture.runAsync(realScheduler::stop);
            try {
                assertThrows(TimeoutException.class, () -> stopping.get(200, TimeUnit.MILLISECONDS));
            } finally {
                release.countDown();
            }
            stopping.get(5, TimeUnit.SECONDS);
        }

        verify(runner).run(TASKS.getFirst());
    }
}
