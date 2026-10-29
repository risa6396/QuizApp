package com.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class JoinRoomRequest {
    @NotBlank
    private String nickname;
    /** Optional: link this play session to a registered User so results persist to their history. */
    private Long userId;
}
