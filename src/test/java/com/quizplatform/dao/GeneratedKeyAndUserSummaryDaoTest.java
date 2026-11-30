package com.quizplatform.dao;

import com.quizplatform.model.UserSummary;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.KeyHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GeneratedKeyAndUserSummaryDaoTest {
    @Test
    void userDaoReturnsGeneratedKey() {
        JdbcTemplate jdbc = jdbcReturningGeneratedKey(101L);

        long id = new UserDao(jdbc).create("Ada", "ada@example.com", "hash", "PARTICIPANT");

        assertEquals(101L, id);
        verify(jdbc).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
    }

    @Test
    void quizDaoReturnsGeneratedKey() {
        JdbcTemplate jdbc = jdbcReturningGeneratedKey(202L);

        long id = new QuizDao(jdbc).create(7L, "Java", "Basics", 20);

        assertEquals(202L, id);
        verify(jdbc).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
    }

    @Test
    void attemptDaoReturnsGeneratedKey() {
        JdbcTemplate jdbc = jdbcReturningGeneratedKey(303L);

        long id = new AttemptDao(jdbc).create(7L, 9L, "IN_PROGRESS");

        assertEquals(303L, id);
        verify(jdbc).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
    }

    @Test
    void userSummaryQueryExcludesPasswordHash() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        String expectedSql = "SELECT id,name,email,role,created_at FROM users ORDER BY created_at DESC";
        UserSummary expected = new UserSummary(1L, "Ada", "ada@example.com", "ADMIN", LocalDateTime.now());
        when(jdbc.query(eq(expectedSql), any(RowMapper.class))).thenReturn(List.of(expected));

        List<UserSummary> summaries = new UserDao(jdbc).findAll();

        assertEquals(List.of(expected), summaries);
        verify(jdbc).query(eq(expectedSql), any(RowMapper.class));
    }

    private JdbcTemplate jdbcReturningGeneratedKey(long id) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        doAnswer(invocation -> {
            KeyHolder keyHolder = invocation.getArgument(1);
            keyHolder.getKeyList().add(Map.of("GENERATED_KEY", id));
            return 1;
        }).when(jdbc).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
        return jdbc;
    }
}
