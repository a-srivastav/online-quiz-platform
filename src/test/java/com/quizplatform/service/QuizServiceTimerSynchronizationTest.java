package com.quizplatform.service;

import com.quizplatform.dao.AttemptDao;
import com.quizplatform.dao.QuestionDao;
import com.quizplatform.dao.QuizDao;
import com.quizplatform.model.Quiz;
import com.quizplatform.model.Question;
import com.quizplatform.model.QuizAttempt;
import com.quizplatform.thread.QuizAttemptTimerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class QuizServiceTimerSynchronizationTest {
    private final QuizDao quizzes = mock(QuizDao.class);
    private final QuestionDao questions = mock(QuestionDao.class);
    private final AttemptDao attempts = mock(AttemptDao.class);
    private final ScoringService scoring = mock(ScoringService.class);
    private final QuizAttemptTimerService timer = mock(QuizAttemptTimerService.class);
    private final QuizServiceImpl service = new QuizServiceImpl(quizzes, questions, attempts, scoring, timer);
    private final TransactionTemplate transactions = new TransactionTemplate(new TestTransactionManager());

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void startSchedulesTimerOnlyAfterCommit() {
        when(quizzes.find(10)).thenReturn(Optional.of(new Quiz(10, 1, "Quiz", "", 15,
                true, LocalDateTime.now())));
        when(questions.byQuiz(10)).thenReturn(List.of(mock(com.quizplatform.model.Question.class)));
        when(attempts.create(10, 20, "IN_PROGRESS")).thenReturn(30L);
        transactions.execute(status -> {
            assertEquals(30L, service.start(10, 20));
            verify(timer, never()).start(anyLong(), anyInt());
            return null;
        });
        verify(timer).start(30L, 15);
    }

    @Test
    void startDoesNotScheduleTimerAfterRollback() {
        when(quizzes.find(10)).thenReturn(Optional.of(new Quiz(10, 1, "Quiz", "", 15,
                true, LocalDateTime.now())));
        when(questions.byQuiz(10)).thenReturn(List.of(mock(com.quizplatform.model.Question.class)));
        when(attempts.create(10, 20, "IN_PROGRESS")).thenReturn(30L);
        transactions.execute(status -> {
            service.start(10, 20);
            status.setRollbackOnly();
            return null;
        });

        verify(timer, never()).start(anyLong(), anyInt());
    }

    @Test
    void submitCancelsTimerOnlyAfterCommit() {
        prepareSubmittableAttempt();
        transactions.execute(status -> {
            service.submit(30, 20, Map.of());
            verify(timer, never()).cancel(anyLong());
            return null;
        });
        verify(timer).cancel(30L);
    }

    @Test
    void successfulSubmissionScoresAndPersistsEachAnswerBeforeCancellingTimer() {
        QuizAttempt attempt = new QuizAttempt(30, 10, 20, 0, 0, "IN_PROGRESS",
                LocalDateTime.now(), null);
        List<Question> quizQuestions = List.of(
                new Question(100, 10, "First", "A", "B", "C", "D", "A", 2),
                new Question(101, 10, "Second", "A", "B", "C", "D", "C", 3),
                new Question(102, 10, "Third", "A", "B", "C", "D", "B", 1));
        Map<Long, String> submittedAnswers = Map.of(100L, "A", 101L, "A", 102L, "D");
        when(attempts.findForUpdate(30)).thenReturn(Optional.of(attempt));
        when(questions.byQuiz(10)).thenReturn(quizQuestions);
        QuizServiceImpl scoringService = new QuizServiceImpl(quizzes, questions, attempts,
                new DefaultScoringService(), timer);

        transactions.execute(status -> {
            assertEquals(30L, scoringService.submit(30, 20, submittedAnswers));
            verify(timer, never()).cancel(anyLong());
            return null;
        });

        verify(attempts).answer(30, 100, "A", true, 2);
        verify(attempts).answer(30, 101, "A", false, 0);
        verify(attempts).answer(30, 102, "D", false, 0);
        verify(attempts).finish(30, 2, 6, "SUBMITTED");
        verify(attempts).addResult(30, 2, 6);
        verify(timer).cancel(30L);
    }

    @Test
    void submitDoesNotCancelTimerAfterRollback() {
        prepareSubmittableAttempt();
        transactions.execute(status -> {
            service.submit(30, 20, Map.of());
            status.setRollbackOnly();
            return null;
        });

        verify(timer, never()).cancel(anyLong());
    }

    private void prepareSubmittableAttempt() {
        QuizAttempt attempt = new QuizAttempt(30, 10, 20, 0, 0, "IN_PROGRESS",
                LocalDateTime.now(), null);
        when(attempts.findForUpdate(30)).thenReturn(Optional.of(attempt));
        when(questions.byQuiz(10)).thenReturn(List.of());
        when(scoring.score(List.of(), Map.of())).thenReturn(0);
    }

    private static class TestTransactionManager extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            // The test manager drives Spring's transaction callbacks without a database.
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            // Commit completion is represented by this manager returning successfully.
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            // A rollback skips registered afterCommit callbacks.
        }
    }
}
