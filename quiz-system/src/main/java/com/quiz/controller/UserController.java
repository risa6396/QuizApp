package com.quiz.controller;

import com.quiz.dto.HostedRoomDTO;
import com.quiz.dto.QuizResultDTO;
import com.quiz.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Account-scoped history lookups. Registration/login live in AuthController. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/{id}/results")
    public List<QuizResultDTO> getResults(@PathVariable Long id) {
        return userService.getResultHistory(id);
    }

    @GetMapping("/{id}/hosted-rooms")
    public List<HostedRoomDTO> getHostedRooms(@PathVariable Long id) {
        return userService.getHostedRooms(id);
    }
}
