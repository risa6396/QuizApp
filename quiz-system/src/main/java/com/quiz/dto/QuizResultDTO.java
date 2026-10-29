package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

/** One row of a user's persisted quiz history, joined from Player + Room + Quiz. */
@Data
@AllArgsConstructor
public class QuizResultDTO {
    private String quizTitle;
    private String roomCode;
    private int score;
    private int rank;
    private int totalPlayers;
    private String roomStatus;
    private LocalDateTime playedAt;
}
