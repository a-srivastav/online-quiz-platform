package com.quizplatform.thread;

import com.quizplatform.dao.AttemptDao;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

class QuizAttemptTimerServiceTest {
    @Test
    void scheduledCallbackExpiresAttempt() {
        AttemptDao attempts = mock(AttemptDao.class);
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        AtomicReference<Runnable> scheduledTask = new AtomicReference<>();
        doAnswer(invocation -> {
            scheduledTask.set(invocation.getArgument(0));
            return future;
        }).when(scheduler).schedule(any(Runnable.class), eq(5L), eq(TimeUnit.MINUTES));
        QuizAttemptTimerService timer = new QuizAttemptTimerService(attempts, scheduler);

        timer.start(42L, 5);
        scheduledTask.get().run();

        verify(attempts).expire(42L);
        verify(future, never()).cancel(false);
        timer.shutdown();
    }

    @Test
    void cancelledTimerCannotExpireAttemptEvenIfItsCallbackRuns() {
        AttemptDao attempts = mock(AttemptDao.class);
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        AtomicReference<Runnable> scheduledTask = new AtomicReference<>();
        when(scheduler.schedule(any(Runnable.class), eq(5L), eq(TimeUnit.MINUTES))).thenAnswer(invocation -> {
            scheduledTask.set(invocation.getArgument(0));
            return future;
        });
        QuizAttemptTimerService timer = new QuizAttemptTimerService(attempts, scheduler);

        timer.start(43L, 5);
        timer.cancel(43L);
        scheduledTask.get().run();

        verify(future).cancel(false);
        verify(attempts, never()).expire(43L);
        timer.shutdown();
    }
}
