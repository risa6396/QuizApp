package com.quiz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Used anywhere a player list is broadcast/returned (room player list, join
 * response). Carries the unique playerId alongside the nickname so the UI
 * can disambiguate two players who happen to have picked the same name —
 * nicknames are display text only, never an identity key.
 */
@Data
@AllArgsConstructor
public class PlayerInfoDTO {
    private Long playerId;
    private String nickname;
}
