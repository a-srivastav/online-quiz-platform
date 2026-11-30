package com.quizplatform.service;

import com.quizplatform.model.AnswerReviewItem;
import com.quizplatform.model.QuizAttempt;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QuizServiceAnswerReviewTest {
    private final com.quizplatform.dao.QuizDao quizzes = mock(com.quizplatform.dao.QuizDao.class);
    private final com.quizplatform.dao.QuestionDao questions = mock(com.quizplatform.dao.QuestionDao.class);
    private final com.quizplatform.dao.AttemptDao attempts = mock(com.quizplatform.dao.AttemptDao.class);
    private final ScoringService scoring = mock(ScoringService.class);
    private final com.quizplatform.thread.QuizAttemptTimerService timer = mock(com.quizplatform.thread.QuizAttemptTimerService.class);
    private final QuizServiceImpl service = new QuizServiceImpl(quizzes, questions, attempts, scoring, timer);

    @Test
    void reviewReturnsPersistedAnswerDetailsForSubmittedAttempt() {
        AnswerReviewItem correct = new AnswerReviewItem(1, "Capital?", "Paris", "Rome", "Oslo", "Lima", "A", "A", true, 2, 2);
        AnswerReviewItem incorrect = new AnswerReviewItem(2, "2 + 2?", "3", "4", "5", "6", "A", "B", false, 0, 1);
        AnswerReviewItem unanswered = new AnswerReviewItem(3, "Sky color?", "Blue", "Green", "Red", "Black", null, "A", false, 0, 1);
        when(attempts.find(7)).thenReturn(Optional.of(attempt(7, "SUBMITTED")));
        when(attempts.reviewAnswers(7)).thenReturn(List.of(correct, incorrect, unanswered));

        List<AnswerReviewItem> result = service.reviewAnswers(7);

        assertEquals(3, result.size());
        assertTrue(result.get(0).isCorrect());
        assertEquals(2, result.get(0).getMarksAwarded());
        assertFalse(result.get(1).isCorrect());
        assertEquals(0, result.get(1).getMarksAwarded());
        assertEquals("Not answered", result.get(2).getSelectedAnswerText());
        assertEquals("A. Blue", result.get(2).getCorrectAnswerText());
        verify(attempts).reviewAnswers(7);
    }

    @Test
    void reviewRejectsInProgressExpiredAndMissingAttemptsBeforeReadingAnswers() {
        when(attempts.find(7)).thenReturn(Optional.of(attempt(7, "IN_PROGRESS")));
        when(attempts.find(8)).thenReturn(Optional.of(attempt(8, "EXPIRED")));
        when(attempts.find(9)).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.reviewAnswers(7));
        assertThrows(IllegalStateException.class, () -> service.reviewAnswers(8));
        assertThrows(NoSuchElementException.class, () -> service.reviewAnswers(9));
        verify(attempts, never()).reviewAnswers(anyLong());
    }

    private QuizAttempt attempt(long id, String status) {
        return new QuizAttempt(id, 2, 3, 0, 0, status, LocalDateTime.now(), null);
    }
}
