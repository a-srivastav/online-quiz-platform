package com.quizplatform.model;

/** Read-only question and response details shown after a quiz attempt is submitted. */
public final class AnswerReviewItem {
    private final long questionId;
    private final String questionText;
    private final String optionA;
    private final String optionB;
    private final String optionC;
    private final String optionD;
    private final String selectedOption;
    private final String correctOption;
    private final boolean correct;
    private final int marksAwarded;
    private final int maximumMarks;

    public AnswerReviewItem(long questionId, String questionText, String optionA, String optionB,
                            String optionC, String optionD, String selectedOption,
                            String correctOption, boolean correct, int marksAwarded, int maximumMarks) {
        this.questionId = questionId;
        this.questionText = questionText;
        this.optionA = optionA;
        this.optionB = optionB;
        this.optionC = optionC;
        this.optionD = optionD;
        this.selectedOption = selectedOption;
        this.correctOption = correctOption;
        this.correct = correct;
        this.marksAwarded = marksAwarded;
        this.maximumMarks = maximumMarks;
    }

    public long getQuestionId() { return questionId; }
    public String getQuestionText() { return questionText; }
    public String getOptionA() { return optionA; }
    public String getOptionB() { return optionB; }
    public String getOptionC() { return optionC; }
    public String getOptionD() { return optionD; }
    public String getSelectedOption() { return selectedOption; }
    public String getCorrectOption() { return correctOption; }
    public boolean isCorrect() { return correct; }
    public int getMarksAwarded() { return marksAwarded; }
    public int getMaximumMarks() { return maximumMarks; }

    public String getSelectedAnswerText() {
        return answerText(selectedOption, "Not answered");
    }

    public String getCorrectAnswerText() {
        return answerText(correctOption, "Unavailable");
    }

    private String answerText(String option, String fallback) {
        if (option == null) return fallback;
        return switch (option) {
            case "A" -> "A. " + optionA;
            case "B" -> "B. " + optionB;
            case "C" -> "C. " + optionC;
            case "D" -> "D. " + optionD;
            default -> fallback;
        };
    }
}
