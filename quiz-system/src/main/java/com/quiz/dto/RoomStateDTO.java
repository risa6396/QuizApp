package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Generic room lifecycle event: PLAYER_JOINED, QUIZ_STARTED, QUIZ_FINISHED, PLAYER_LEFT */
@Data
@AllArgsConstructor
public class RoomStateDTO {
    private String event;
    private String message;
    private Object payload;
}
