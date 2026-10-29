package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Used by GET /api/quizzes — a lightweight list-view shape, not the full Quiz with question bodies. */
@Data
@AllArgsConstructor
public class QuizSummaryDTO {
    private Long id;
    private String title;
    private String description;
    private int questionCount;
    private boolean publicQuiz;
    /** Null for the built-in demo quiz (no owner); otherwise the creator's username, for display like "by Radhika". */
    private String ownerUsername;
}
