package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class QuestionClosedDTO {
    private Long questionId;
    private int correctOption;
    private long totalResponses;
}
