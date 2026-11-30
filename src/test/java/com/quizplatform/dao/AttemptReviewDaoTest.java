package com.quizplatform.dao;

import com.quizplatform.model.AnswerReviewItem;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttemptReviewDaoTest {
    @Test
    void reviewQueryScopesSubmittedAnswersToTheAttemptQuiz() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AnswerReviewItem row = new AnswerReviewItem(11, "Question", "A text", "B text", "C text", "D text",
                "B", "A", false, 0, 2);
        when(jdbc.query(any(String.class), any(RowMapper.class), eq(73L))).thenReturn(List.of(row));

        List<AnswerReviewItem> items = new AttemptDao(jdbc).reviewAnswers(73L);

        assertEquals(List.of(row), items);
        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), eq(73L));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("qa.status='SUBMITTED'"));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("q.quiz_id=qa.quiz_id"));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("a.attempt_id=qa.id"));
        org.junit.jupiter.api.Assertions.assertTrue(sql.getValue().contains("WHERE qa.id=?"));
    }

    @Test
    void quizAttemptExistenceCheckUsesBoundQuizId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(any(String.class), eq(Boolean.class), eq(33L))).thenReturn(true);

        boolean hasAttempts = new AttemptDao(jdbc).hasAnyForQuiz(33L);

        assertEquals(true, hasAttempts);
        verify(jdbc).queryForObject("SELECT EXISTS(SELECT 1 FROM quiz_attempts WHERE quiz_id=?)", Boolean.class, 33L);
    }
}
