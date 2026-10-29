package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Sent to all players when a new question starts. Never includes the correct answer. */
@Data
@AllArgsConstructor
public class QuestionBroadcastDTO {
    private Long questionId;
    private int questionNumber;   // 1-indexed for display
    private int totalQuestions;
    private String text;
    private String[] options;
    private int timeLimitSeconds;
    private long serverStartEpochMs; // client can compute remaining time precisely
}
