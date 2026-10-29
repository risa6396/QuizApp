package com.quiz.dto;

import com.quiz.model.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank
    private String username;
    @NotBlank
    @Size(min = 4, message = "Password must be at least 4 characters.")
    private String password;
    @NotNull
    private UserRole role;
}
