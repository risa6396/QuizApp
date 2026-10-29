package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.util.List;

@Data
@AllArgsConstructor
public class JoinRoomResponse {
    private Long playerId;
    private String roomCode;
    private String quizTitle;
    private String roomStatus;
    private List<PlayerInfoDTO> currentPlayers;
}
