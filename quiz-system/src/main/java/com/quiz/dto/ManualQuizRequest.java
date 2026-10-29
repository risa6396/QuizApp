package com.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import java.util.List;

/** Body for POST /api/quizzes (the "Manual Entry" builder page) — kept separate from the Quiz entity so the API isn't binding raw JPA entities from client JSON. */
@Data
public class ManualQuizRequest {
    @NotBlank
    private String title;
    private String description;
    private boolean publicQuiz;
    private Long ownerUserId;
    @NotEmpty
    private List<QuestionInput> questions;

    @Data
    public static class QuestionInput {
        private String text;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private int correctOption;
        private int points;
        private int timeLimitSeconds;
        private int questionOrder;
    }
}
