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
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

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
        Runnable firstRun = firstRun();

        firstRun.run();

        verify(runner).run(TASKS.getFirst());
        verify(pool).schedule(any(Runnable.class), eq(expectedDelay), eq(TimeUnit.MILLISECONDS));
    }

    @Test
    void stopCancelsAndPreventsNewRuns() {
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(pool).schedule(any(Runnable.class), eq(0L), eq(TimeUnit.MILLISECONDS));
        scheduler.start(List.of(TASKS.getFirst()), 2, Duration.ofSeconds(10), runner);
        Runnable firstRun = firstRun();

        scheduler.stop();
        firstRun.run();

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
        Runnable firstRun = firstRun();

        firstRun.run();

        assertTrue(Thread.interrupted());
        verify(future, never()).cancel(false);
    }

    private Runnable firstRun() {
        ArgumentCaptor<Runnable> firstRun = ArgumentCaptor.forClass(Runnable.class);
        verify(pool).schedule(firstRun.capture(), eq(0L), eq(TimeUnit.MILLISECONDS));
        return firstRun.getValue();
    }
}
