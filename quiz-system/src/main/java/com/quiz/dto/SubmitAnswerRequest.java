package com.quiz.dto;

import lombok.Data;

@Data
public class SubmitAnswerRequest {
    private Long playerId;
    private Long questionId;
    private int selectedOption; // 0-3
    /** client-reported ms elapsed since question was shown; server also validates server-side timing */
    private long clientElapsedMs;
}
