package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class HostedRoomDTO {
    private String roomCode;
    private String quizTitle;
    private String status; // WAITING / IN_PROGRESS / FINISHED
    private int playerCount;
    private LocalDateTime createdAt;
}
