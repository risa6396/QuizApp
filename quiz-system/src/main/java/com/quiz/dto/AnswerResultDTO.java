package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AnswerResultDTO {
    private boolean correct;
    private int pointsAwarded;
    private int totalScore;
    private int correctOption;
}
