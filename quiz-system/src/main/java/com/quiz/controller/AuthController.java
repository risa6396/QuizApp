package com.quiz.controller;

import com.quiz.dto.LoginRequest;
import com.quiz.dto.RegisterRequest;
import com.quiz.dto.UserDTO;
import com.quiz.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public UserDTO register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req.getUsername(), req.getPassword(), req.getRole());
    }

    @PostMapping("/login")
    public UserDTO login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req.getUsername(), req.getPassword());
    }
}
