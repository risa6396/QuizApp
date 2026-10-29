package com.quiz.controller;

import com.quiz.dto.*;
import com.quiz.service.GameEngineService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST entry points for room setup. Actual real-time gameplay (questions,
 * answers, leaderboard) travels over the WebSocket/STOMP channel — see
 * {@link QuizWebSocketController} and WebSocketConfig for topic layout.
 */
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomController {

    private final GameEngineService gameEngineService;

    @PostMapping
    public CreateRoomResponse createRoom(@Valid @RequestBody CreateRoomRequest req) {
        return gameEngineService.createRoom(req.getQuizId(), req.getHostName(), req.getHostUserId());
    }

    @PostMapping("/{code}/join")
    public JoinRoomResponse joinRoom(@PathVariable String code, @Valid @RequestBody JoinRoomRequest req) {
        return gameEngineService.joinRoom(code.toUpperCase(), req.getNickname(), req.getUserId());
    }

    @PostMapping("/{code}/start")
    public void startQuiz(@PathVariable String code) {
        gameEngineService.startQuiz(code.toUpperCase());
    }

    /** Fetch current status + leaderboard on demand — used by results.html, which may load well after any live broadcast. */
    @GetMapping("/{code}/summary")
    public RoomSummaryDTO getSummary(@PathVariable String code) {
        return gameEngineService.getRoomSummary(code.toUpperCase());
    }

    /** Current player roster, fetched on load by waiting.html so a just-joined player immediately sees who else is there. */
    @GetMapping("/{code}/players")
    public List<PlayerInfoDTO> getPlayers(@PathVariable String code) {
        return gameEngineService.getPlayerList(code.toUpperCase());
    }
}
