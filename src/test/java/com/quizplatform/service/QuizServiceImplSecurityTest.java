package com.quizplatform.service;

import com.quizplatform.dao.AttemptDao;
import com.quizplatform.dao.QuestionDao;
import com.quizplatform.dao.QuizDao;
import com.quizplatform.model.QuizAttempt;
import com.quizplatform.thread.QuizAttemptTimerService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class QuizServiceImplSecurityTest {
    private final QuizDao quizzes = mock(QuizDao.class);
    private final QuestionDao questions = mock(QuestionDao.class);
    private final AttemptDao attempts = mock(AttemptDao.class);
    private final ScoringService scoring = mock(ScoringService.class);
    private final QuizAttemptTimerService timer = mock(QuizAttemptTimerService.class);
    private final QuizServiceImpl service = new QuizServiceImpl(quizzes, questions, attempts, scoring, timer);

    @Test
    void duplicateSubmissionIsRejectedWithoutWritingAnswersOrResults() {
        QuizAttempt submitted = new QuizAttempt(8, 22, 100, 1, 1, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now());
        when(attempts.findForUpdate(8)).thenReturn(Optional.of(submitted));

        assertThrows(IllegalStateException.class, () -> service.submit(8, 100, Map.of(5L, "A")));

        verify(attempts, never()).answer(anyLong(), anyLong(), any(), anyBoolean(), anyInt());
        verify(attempts, never()).finish(anyLong(), anyInt(), anyInt(), anyString());
        verify(attempts, never()).addResult(anyLong(), anyInt(), anyInt());
    }

    @Test
    void aDifferentParticipantCannotSubmitAnAttempt() {
        QuizAttempt inProgress = new QuizAttempt(8, 22, 100, 0, 0, "IN_PROGRESS", LocalDateTime.now(), null);
        when(attempts.findForUpdate(8)).thenReturn(Optional.of(inProgress));

        assertThrows(IllegalStateException.class, () -> service.submit(8, 200, Map.of(5L, "A")));

        verify(attempts, never()).answer(anyLong(), anyLong(), any(), anyBoolean(), anyInt());
        verify(attempts, never()).addResult(anyLong(), anyInt(), anyInt());
    }
}
