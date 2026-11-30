package com.quizplatform.controller;

import com.quizplatform.config.WebSecurityConfig;
import com.quizplatform.dao.AttemptDao;
import com.quizplatform.dao.QuestionDao;
import com.quizplatform.dao.QuizDao;
import com.quizplatform.dao.UserDao;
import com.quizplatform.model.Participant;
import com.quizplatform.model.AnswerReviewItem;
import com.quizplatform.model.Question;
import com.quizplatform.model.Quiz;
import com.quizplatform.model.QuizAttempt;
import com.quizplatform.model.QuizCreator;
import com.quizplatform.model.UserSummary;
import com.quizplatform.service.AuthService;
import com.quizplatform.service.QuizService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@WebMvcTest(HomeController.class)
@Import({WebSecurityConfig.class, GlobalExceptionHandler.class})
class HomeControllerSecurityTest {
    @Autowired private MockMvc mvc;
    @MockBean private AuthService auth;
    @MockBean private UserDao users;
    @MockBean private QuizDao quizzes;
    @MockBean private QuestionDao questions;
    @MockBean private AttemptDao attempts;
    @MockBean private QuizService quizService;

    private MockHttpSession session(com.quizplatform.model.User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", user);
        return session;
    }

    private Quiz quiz(long id, long owner) {
        return new Quiz(id, owner, "Owned quiz", "Description", 20, false, LocalDateTime.now());
    }

    @Test
    void guestsAreRedirectedFromProtectedRoutes() throws Exception {
        mvc.perform(get("/creator/quizzes/new"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/history"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/admin/reports"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/attempts/7"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    void wrongRolesAreForbidden() throws Exception {
        mvc.perform(get("/creator/quizzes/new").session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/reports").session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminDashboardUsesSafeUserSummaries() throws Exception {
        when(users.findAll()).thenReturn(List.of(new UserSummary(5, "Sample user", "sample@example.com", "PARTICIPANT", LocalDateTime.now())));
        when(quizzes.all()).thenReturn(List.of());
        when(attempts.report()).thenReturn(List.of());

        mvc.perform(get("/dashboard").session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sample user")))
                .andExpect(content().string(not(containsString("password_hash"))));
    }

    @Test
    void creatorCannotManageAnotherCreatorsQuiz() throws Exception {
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 200)));

        mvc.perform(get("/creator/quizzes/22/questions")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(questions);
    }

    @Test
    void creatorCannotLoadQuestionDetailsFromAnotherQuiz() throws Exception {
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 100)));
        when(questions.find(81L)).thenReturn(Optional.of(new Question(81, 99, "Secret question", "a", "b", "c", "d", "A", 1)));

        mvc.perform(get("/creator/quizzes/22/questions/81/edit")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("Secret question"))));
    }

    @Test
    void creatorCanStillEditQuestionFromOwnedQuiz() throws Exception {
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 100)));
        when(questions.find(81L)).thenReturn(Optional.of(new Question(81, 22, "My question", "a", "b", "c", "d", "A", 1)));

        mvc.perform(get("/creator/quizzes/22/questions/81/edit")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("My question")));
    }

    @Test
    void missingQuizReturnsNotFound() throws Exception {
        when(quizzes.find(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/creator/quizzes/404/questions")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("requested resource was not found")));
    }

    @Test
    void missingQuestionReturnsNotFoundWithoutDetails() throws Exception {
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 100)));
        when(questions.find(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/creator/quizzes/22/questions/404/edit")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("requested resource was not found")))
                .andExpect(content().string(not(containsString("No value present"))));
    }

    @Test
    void missingAttemptIsDeniedWithoutRevealingAttemptExistence() throws Exception {
        when(attempts.find(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/attempts/404")
                        .session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("You do not have permission")))
                .andExpect(content().string(not(containsString("Attempt not found"))));
    }

    @Test
    void missingResultReturnsNotFoundWithoutDatabaseDetails() throws Exception {
        when(attempts.result(404L)).thenThrow(new EmptyResultDataAccessException(1));

        mvc.perform(get("/results/404")
                        .session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("requested resource was not found")))
                .andExpect(content().string(not(containsString("EmptyResultDataAccessException"))));
    }

    @Test
    void invalidNumericIdentifiersReturnSafeBadRequest() throws Exception {
        mvc.perform(get("/creator/quizzes/not-a-number/questions")
                        .session(session(new QuizCreator(100, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("submitted values")))
                .andExpect(content().string(not(containsString("MethodArgumentTypeMismatchException"))));

        mvc.perform(get("/attempts/not-a-number")
                        .session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("submitted values")));
    }

    @Test
    void unexpectedErrorsReturnGenericServerError() throws Exception {
        when(users.findAll()).thenThrow(new RuntimeException("database connection secret"));

        mvc.perform(get("/dashboard")
                        .session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("An unexpected error occurred")))
                .andExpect(content().string(not(containsString("database connection secret"))));
    }

    @Test
    void creatorInputsRespectQuizAndQuestionDatabaseLimits() throws Exception {
        MockHttpSession creatorSession = session(new QuizCreator(2, "Creator", "c@example.com", "hash"));

        mvc.perform(post("/creator/quizzes").with(csrf()).session(creatorSession)
                        .param("title", "Q".repeat(181)).param("durationMinutes", "20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("at most 180 characters")));
        verify(quizzes, never()).create(anyLong(), anyString(), anyString(), anyInt());

        when(quizzes.find(33L)).thenReturn(Optional.of(quiz(33, 2)));
        mvc.perform(post("/creator/quizzes/33/questions").with(csrf()).session(creatorSession)
                        .param("text", "Question").param("optionA", "A".repeat(501)).param("optionB", "B")
                        .param("optionC", "C").param("optionD", "D").param("correctOption", "A").param("points", "1"))
                .andExpect(status().isBadRequest());
        verify(questions, never()).create(anyLong(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void nonNumericFormValuesReturnBadRequest() throws Exception {
        MockHttpSession creatorSession = session(new QuizCreator(2, "Creator", "c@example.com", "hash"));

        mvc.perform(post("/creator/quizzes").with(csrf()).session(creatorSession)
                        .param("title", "Valid title").param("durationMinutes", "invalid"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/creator/quizzes/33/questions").with(csrf()).session(creatorSession)
                        .param("text", "Question").param("optionA", "A").param("optionB", "B")
                        .param("optionC", "C").param("optionD", "D").param("correctOption", "A").param("points", "invalid"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(quizzes, questions);
    }

    @Test
    void participantCannotOpenAnotherParticipantsAttempt() throws Exception {
        when(attempts.find(7L)).thenReturn(Optional.of(new QuizAttempt(7, 22, 200, 0, 0, "IN_PROGRESS", LocalDateTime.now(), null)));

        mvc.perform(get("/attempts/7")
                        .session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(quizzes, quizService);
    }

    @Test
    void participantCannotViewAnotherParticipantsResult() throws Exception {
        when(attempts.find(7L)).thenReturn(Optional.of(new QuizAttempt(7, 22, 200, 1, 4, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now())));

        mvc.perform(get("/results/7")
                        .session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());
        verify(attempts, never()).result(anyLong());
    }

    @Test
    void csrfIsRequiredForLoginRegistrationLogoutAndQuizChanges() throws Exception {
        mvc.perform(post("/login").param("email", "p@example.com").param("password", "correct-password"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/register").param("name", "Learner").param("email", "p@example.com").param("password", "long-password").param("role", "PARTICIPANT"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/creator/quizzes").session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))).param("title", "Quiz"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(auth, quizzes);
    }

    @Test
    void validCsrfAllowsLoginAndRotatesSessionId() throws Exception {
        Participant participant = new Participant(1, "Learner", "p@example.com", "hash");
        when(auth.login("p@example.com", "correct-password")).thenReturn(participant);
        MockHttpSession session = new MockHttpSession();
        String oldId = session.getId();

        mvc.perform(post("/login").with(csrf()).session(session)
                        .param("email", "p@example.com").param("password", "correct-password"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/dashboard"))
                .andExpect(result -> {
                    HttpSession updatedSession = result.getRequest().getSession(false);
                    assertNotEquals(oldId, updatedSession.getId());
                    org.junit.jupiter.api.Assertions.assertSame(participant, updatedSession.getAttribute("user"));
                });
    }

    @Test
    void failedLoginDoesNotRotateOrAuthenticateSession() throws Exception {
        when(auth.login("p@example.com", "wrong-password")).thenThrow(new IllegalArgumentException("Email or password is incorrect."));
        MockHttpSession session = new MockHttpSession();
        String oldId = session.getId();

        mvc.perform(post("/login").with(csrf()).session(session)
                        .param("email", "p@example.com").param("password", "wrong-password"))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    HttpSession current = result.getRequest().getSession(false);
                    org.junit.jupiter.api.Assertions.assertEquals(oldId, current.getId());
                    org.junit.jupiter.api.Assertions.assertNull(current.getAttribute("user"));
                });
    }

    @Test
    void validCsrfAllowsRegistrationLogoutAndQuizOperations() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("name", "Learner").param("email", "p@example.com").param("password", "long-password").param("role", "PARTICIPANT"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?registered"));
        verify(auth).register("Learner", "p@example.com", "long-password", "PARTICIPANT");

        MockHttpSession loggedInSession = session(new Participant(1, "Learner", "p@example.com", "hash"));
        mvc.perform(post("/logout").with(csrf()).session(loggedInSession))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/"));
        org.junit.jupiter.api.Assertions.assertTrue(loggedInSession.isInvalid());

        when(quizzes.create(2, "New quiz", "", 20)).thenReturn(33L);
        mvc.perform(post("/creator/quizzes").with(csrf())
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash")))
                        .param("title", "New quiz"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/creator/quizzes/33/questions"));

        when(quizService.start(33, 1)).thenReturn(44L);
        mvc.perform(post("/quizzes/33/start").with(csrf())
                        .session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/attempts/44"));
        verify(quizService).start(33, 1);
    }

    @Test
    void validCsrfAllowsQuestionChangesPublicationDeletionAndAnswerSubmission() throws Exception {
        Quiz ownedQuiz = quiz(33, 2);
        Question existingQuestion = new Question(81, 33, "Question", "A", "B", "C", "D", "A", 1);
        when(quizzes.find(33L)).thenReturn(Optional.of(ownedQuiz));
        when(questions.byQuiz(33L)).thenReturn(List.of(existingQuestion));
        when(questions.find(81L)).thenReturn(Optional.of(existingQuestion));

        mvc.perform(post("/creator/quizzes/33/questions").with(csrf())
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash")))
                        .param("text", "New question").param("optionA", "A").param("optionB", "B")
                        .param("optionC", "C").param("optionD", "D").param("correctOption", "A").param("points", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/creator/quizzes/33/questions"));
        verify(questions).create(33, "New question", "A", "B", "C", "D", "A", 1);

        mvc.perform(post("/creator/quizzes/33/publish").with(csrf())
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash")))
                        .param("published", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/dashboard"));
        verify(quizzes).update(33, 2, "Owned quiz", "Description", 20, true);

        mvc.perform(post("/creator/quizzes/33/questions/81/delete").with(csrf())
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/creator/quizzes/33/questions"));
        verify(questions).delete(81, 33);

        when(quizService.submit(7, 1, Map.of(81L, "A"))).thenReturn(7L);
        mvc.perform(post("/attempts/7/submit").with(csrf())
                        .session(session(new Participant(1, "Learner", "p@example.com", "hash"))).param("q_81", "A"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/results/7"));
        verify(quizService).submit(7, 1, Map.of(81L, "A"));
    }

    @Test
    void reviewAnswersIsAvailableToOwnerCreatorAndAdminOnlyAfterSubmission() throws Exception {
        QuizAttempt submitted = new QuizAttempt(7, 22, 100, 2, 3, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now());
        when(attempts.find(7L)).thenReturn(Optional.of(submitted));
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 200)));
        when(quizService.reviewAnswers(7L)).thenReturn(List.of(new AnswerReviewItem(1, "Question?", "One", "Two", "Three", "Four", "A", "B", false, 0, 2)));

        mvc.perform(get("/results/7/review").session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Question?")))
                .andExpect(content().string(containsString("Correct answer"))).andExpect(content().string(containsString("0 / 2 marks")));
        mvc.perform(get("/results/7/review").session(session(new QuizCreator(200, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isOk());
        mvc.perform(get("/results/7/review").session(session(new QuizCreator(201, "Other creator", "other@example.com", "hash"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/results/7/review").session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isOk());
        verify(quizService, times(3)).reviewAnswers(7L);
    }

    @Test
    void reviewRejectsGuestsOtherParticipantsAndUnsubmittedAttemptsBeforeLoadingCorrectAnswers() throws Exception {
        mvc.perform(get("/results/7/review")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        when(attempts.find(7L)).thenReturn(Optional.of(new QuizAttempt(7, 22, 200, 0, 3, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now())));
        mvc.perform(get("/results/7/review").session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());

        when(attempts.find(8L)).thenReturn(Optional.of(new QuizAttempt(8, 22, 100, 0, 3, "IN_PROGRESS", LocalDateTime.now(), null)));
        when(attempts.find(9L)).thenReturn(Optional.of(new QuizAttempt(9, 22, 100, 0, 3, "EXPIRED", LocalDateTime.now(), null)));
        MockHttpSession owner = session(new Participant(100, "Learner", "p@example.com", "hash"));
        mvc.perform(get("/results/8/review").session(owner)).andExpect(status().isBadRequest());
        mvc.perform(get("/results/9/review").session(owner)).andExpect(status().isBadRequest());
        verify(quizService, never()).reviewAnswers(anyLong());
    }

    @Test
    void reviewHidesMissingAttemptsFromParticipantsAndReturnsNotFoundToAdmin() throws Exception {
        when(attempts.find(404L)).thenReturn(Optional.empty());
        mvc.perform(get("/results/404/review").session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/results/404/review").session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isNotFound()).andExpect(content().string(not(containsString("Attempt not found"))));
        verify(quizService, never()).reviewAnswers(anyLong());
    }

    @Test
    void activeQuizHtmlDoesNotExposeCorrectnessMetadata() throws Exception {
        when(attempts.find(5L)).thenReturn(Optional.of(new QuizAttempt(5, 22, 100, 0, 0, "IN_PROGRESS", LocalDateTime.now(), null)));
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 200)));
        when(quizService.questions(22L)).thenReturn(List.of(new Question(1, 22, "Question?", "One", "Two", "Three", "Four", "B", 1)));

        mvc.perform(get("/attempts/5").session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("correctOption"))))
                .andExpect(content().string(not(containsString("Correct answer"))))
                .andExpect(content().string(not(containsString("data-correct"))));
    }

    @Test
    void questionEditAndDeleteAreBlockedAfterAnyAttemptButAllowedBeforeAttempts() throws Exception {
        Quiz ownedQuiz = quiz(33, 2);
        Question question = new Question(81, 33, "Question", "A", "B", "C", "D", "A", 1);
        when(quizzes.find(33L)).thenReturn(Optional.of(ownedQuiz));
        when(questions.find(81L)).thenReturn(Optional.of(question));
        when(attempts.hasAnyForQuiz(33L)).thenReturn(true);
        MockHttpSession creator = session(new QuizCreator(2, "Creator", "c@example.com", "hash"));

        mvc.perform(get("/creator/quizzes/33/questions/81/edit").session(creator))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("cannot be edited or deleted")));
        mvc.perform(post("/creator/quizzes/33/questions").with(csrf()).session(creator)
                        .param("questionId", "81").param("text", "Updated").param("optionA", "A").param("optionB", "B")
                        .param("optionC", "C").param("optionD", "D").param("correctOption", "A").param("points", "1"))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("cannot be edited or deleted")));
        mvc.perform(post("/creator/quizzes/33/questions/81/delete").with(csrf()).session(creator))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("cannot be edited or deleted")));
        verify(questions, never()).update(anyLong(), anyLong(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyInt());
        verify(questions, never()).delete(anyLong(), anyLong());

        when(attempts.hasAnyForQuiz(33L)).thenReturn(false);
        mvc.perform(get("/creator/quizzes/33/questions/81/edit").session(creator)).andExpect(status().isOk());
        mvc.perform(post("/creator/quizzes/33/questions").with(csrf()).session(creator)
                        .param("questionId", "81").param("text", "Updated question").param("optionA", "A").param("optionB", "B")
                        .param("optionC", "C").param("optionD", "D").param("correctOption", "A").param("points", "1"))
                .andExpect(status().is3xxRedirection());
        verify(questions).update(81, 33, "Updated question", "A", "B", "C", "D", "A", 1);
        mvc.perform(post("/creator/quizzes/33/questions/81/delete").with(csrf()).session(creator)).andExpect(status().is3xxRedirection());
        verify(questions).delete(81, 33);
    }

    @Test
    void getStartRouteDoesNotCreateAnAttempt() throws Exception {
        mvc.perform(get("/quizzes/33/start")
                        .session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(quizService);
    }

    @Test
    void loginAndRegistrationFormsRenderCsrfTokens() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get("/register"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void participantAndCreatorActionFormsRenderCsrfTokens() throws Exception {
        when(quizService.available()).thenReturn(List.of(quiz(33, 2)));
        mvc.perform(get("/dashboard").session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("/quizzes/33/start")));

        when(quizzes.byCreator(2)).thenReturn(List.of(quiz(33, 2)));
        when(attempts.forCreator(2)).thenReturn(List.of());
        mvc.perform(get("/dashboard").session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void questionAndAttemptFormsRenderCsrfTokens() throws Exception {
        when(quizzes.find(33L)).thenReturn(Optional.of(quiz(33, 2)));
        when(questions.byQuiz(33L)).thenReturn(List.of(new Question(81, 33, "Question", "A", "B", "C", "D", "A", 1)));
        mvc.perform(get("/creator/quizzes/33/questions")
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get("/creator/quizzes/33/questions/new")
                        .session(session(new QuizCreator(2, "Creator", "c@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));

        when(attempts.find(7L)).thenReturn(Optional.of(new QuizAttempt(7, 33, 1, 0, 1, "IN_PROGRESS", LocalDateTime.now(), null)));
        when(quizService.questions(33)).thenReturn(List.of(new Question(81, 33, "Question", "A", "B", "C", "D", "A", 1)));
        mvc.perform(get("/attempts/7")
                        .session(session(new Participant(1, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void resultOwnerCanViewTheirResult() throws Exception {
        QuizAttempt ownAttempt = new QuizAttempt(7, 22, 100, 1, 4, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now());
        when(attempts.find(7L)).thenReturn(Optional.of(ownAttempt));
        when(attempts.result(7L)).thenReturn(Map.of("quiz_title", "Quiz", "score", 1, "total_points", 4, "percentage", 25.0));

        mvc.perform(get("/results/7").session(session(new Participant(100, "Learner", "p@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Quiz")));
    }

    @Test
    void onlyTheOwningCreatorAndAdminCanViewOtherParticipantsResults() throws Exception {
        QuizAttempt attempt = new QuizAttempt(7, 22, 200, 1, 4, "SUBMITTED", LocalDateTime.now(), LocalDateTime.now());
        when(attempts.find(7L)).thenReturn(Optional.of(attempt));
        when(quizzes.find(22L)).thenReturn(Optional.of(quiz(22, 100)));
        when(attempts.result(7L)).thenReturn(Map.of("quiz_title", "Quiz", "score", 1, "total_points", 4, "percentage", 25.0));

        mvc.perform(get("/results/7").session(session(new QuizCreator(99, "Other creator", "other@example.com", "hash"))))
                .andExpect(status().isForbidden());
        verify(attempts, never()).result(7L);

        mvc.perform(get("/results/7").session(session(new QuizCreator(100, "Owner", "owner@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Quiz")));

        mvc.perform(get("/results/7").session(session(new com.quizplatform.model.Admin(1, "Admin", "admin@example.com", "hash"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Quiz")));
    }
}
