package com.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateRoomRequest {
    @NotNull
    private Long quizId;
    @NotBlank
    private String hostName;
    /** Optional: link this room to a registered User so hosting shows up in their history. */
    private Long hostUserId;
}
