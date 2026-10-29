package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LeaderboardEntryDTO {
    private Long playerId; // included so the UI can tell apart players who share a nickname
    private String nickname;
    private int score;
    private int rank;
}
