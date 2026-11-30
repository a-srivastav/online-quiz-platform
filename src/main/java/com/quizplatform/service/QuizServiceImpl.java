package com.quizplatform.service;

import com.quizplatform.dao.AttemptDao;
import com.quizplatform.dao.QuestionDao;
import com.quizplatform.dao.QuizDao;
import com.quizplatform.exception.QuizNotFoundException;
import com.quizplatform.model.Question;
import com.quizplatform.model.Quiz;
import com.quizplatform.model.QuizAttempt;
import com.quizplatform.model.AnswerReviewItem;
import com.quizplatform.thread.QuizAttemptTimerService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Implements quiz availability, attempt lifecycle, and answer submission rules. */
@Service
public class QuizServiceImpl implements QuizService {
    private final QuizDao quizzes;
    private final QuestionDao questions;
    private final AttemptDao attempts;
    private final ScoringService scoring;
    private final QuizAttemptTimerService timer;

    public QuizServiceImpl(QuizDao quizzes, QuestionDao questions, AttemptDao attempts,
                           ScoringService scoring, QuizAttemptTimerService timer) {
        this.quizzes = quizzes;
        this.questions = questions;
        this.attempts = attempts;
        this.scoring = scoring;
        this.timer = timer;
    }

    /** Returns only quizzes that creators have published. */
    public List<Quiz> available() {
        return quizzes.allPublished();
    }

    /** Returns a quiz's questions, after confirming that the quiz exists. */
    public List<Question> questions(long id) {
        if (quizzes.find(id).isEmpty()) {
            throw new QuizNotFoundException("Quiz not found.");
        }
        return questions.byQuiz(id);
    }

    /** Creates a timed attempt for an available quiz containing at least one question. */
    @Transactional
    public long start(long quizId, long participant) {
        Quiz quiz = quizzes.find(quizId)
                .filter(Quiz::isPublished)
                .orElseThrow(() -> new QuizNotFoundException("This quiz is not available."));
        if (questions.byQuiz(quizId).isEmpty()) {
            throw new IllegalStateException("This quiz has no questions yet.");
        }

        long attemptId = attempts.create(quizId, participant, "IN_PROGRESS");
        afterCommit(() -> timer.start(attemptId, quiz.getDurationMinutes()));
        return attemptId;
    }

    /** Validates and scores answers, saves the result, then cancels the timer after commit. */
    @Transactional
    public long submit(long attemptId, long participant, Map<Long, String> answers) {
        QuizAttempt attempt = attempts.findForUpdate(attemptId)
                .filter(existing -> existing.getParticipantId() == participant
                        && "IN_PROGRESS".equals(existing.getStatus()))
                .orElseThrow(() -> new IllegalStateException(
                        "Attempt is unavailable, expired, or already submitted."));

        List<Question> quizQuestions = questions.byQuiz(attempt.getQuizId());
        Map<Long, String> safeAnswers = new HashMap<>();
        for (Question question : quizQuestions) {
            String answer = answers == null ? null : answers.get(question.getId());
            if (answer != null && answer.matches("[ABCD]")) {
                safeAnswers.put(question.getId(), answer);
            }
        }

        int score = scoring.score(quizQuestions, safeAnswers);
        int total = quizQuestions.stream().mapToInt(Question::getPoints).sum();
        for (Question question : quizQuestions) {
            String choice = safeAnswers.get(question.getId());
            boolean correct = choice != null && question.getCorrectOption().equalsIgnoreCase(choice);
            attempts.answer(attemptId, question.getId(), choice, correct,
                    correct ? question.getPoints() : 0);
        }
        attempts.finish(attemptId, score, total, "SUBMITTED");
        attempts.addResult(attemptId, score, total);
        afterCommit(() -> timer.cancel(attemptId));
        return attemptId;
    }

    /** Returns answer details only for a submitted attempt. */
    @Transactional(readOnly = true)
    public List<AnswerReviewItem> reviewAnswers(long attemptId) {
        QuizAttempt attempt = attempts.find(attemptId)
                .orElseThrow(() -> new NoSuchElementException("Attempt not found."));
        if (!"SUBMITTED".equals(attempt.getStatus())) {
            throw new IllegalStateException("Answer review is available only after submission.");
        }
        return List.copyOf(attempts.reviewAnswers(attemptId));
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
