package com.quizplatform.controller;

import com.quizplatform.config.AppConfig;
import com.quizplatform.config.WebSecurityConfig;
import com.quizplatform.dao.AttemptDao;
import com.quizplatform.dao.QuestionDao;
import com.quizplatform.dao.QuizDao;
import com.quizplatform.dao.UserDao;
import com.quizplatform.service.AuthService;
import com.quizplatform.service.QuizService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HomeController.class)
@Import({AppConfig.class, AuthService.class, WebSecurityConfig.class, GlobalExceptionHandler.class})
class RegistrationValidationMvcTest {
    @Autowired
    private MockMvc mvc;

    @MockBean
    private UserDao users;
    @MockBean
    private QuizDao quizzes;
    @MockBean
    private QuestionDao questions;
    @MockBean
    private AttemptDao attempts;
    @MockBean
    private QuizService quizService;

    @Test
    void emptyNameShowsValidationMessageAndCreatesNoAccount() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("name", "")
                        .param("email", "learner@example.com")
                        .param("password", "long-password")
                        .param("role", "PARTICIPANT"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Name is required")));

        verify(users, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void invalidEmailShowsValidationMessageAndCreatesNoAccount() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("name", "Learner")
                        .param("email", "not-an-email")
                        .param("password", "long-password")
                        .param("role", "PARTICIPANT"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Enter a valid email address")));

        verify(users, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void shortPasswordShowsValidationMessageAndCreatesNoAccount() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("name", "Learner")
                        .param("email", "learner@example.com")
                        .param("password", "short")
                        .param("role", "PARTICIPANT"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("at least 8 characters")));

        verify(users, never()).create(anyString(), anyString(), anyString(), anyString());
    }
}
