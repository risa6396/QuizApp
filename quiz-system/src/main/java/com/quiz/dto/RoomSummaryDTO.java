package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.util.List;

/** Room status + leaderboard, fetchable on demand (results.html uses this instead of only relying on a live broadcast). */
@Data
@AllArgsConstructor
public class RoomSummaryDTO {
    private String roomCode;
    private String quizTitle;
    private String status; // WAITING / IN_PROGRESS / FINISHED
    private List<LeaderboardEntryDTO> leaderboard;
}
