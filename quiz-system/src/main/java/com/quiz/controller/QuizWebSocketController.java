package com.quiz.controller;

import com.quiz.dto.SubmitAnswerRequest;
import com.quiz.service.GameEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

/**
 * STOMP message handlers. Clients connect to /ws, subscribe to
 * /topic/room/{code}/* for broadcasts, and send answers here.
 */
@Controller
@RequiredArgsConstructor
public class QuizWebSocketController {

    private final GameEngineService gameEngineService;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/room/{code}/answer")
    public void submitAnswer(@DestinationVariable String code, SubmitAnswerRequest request) {
        try {
            gameEngineService.submitAnswer(code.toUpperCase(), request);
        } catch (RuntimeException ex) {
            // Notify only the submitting player of the rejection (e.g. late/duplicate answer)
            messagingTemplate.convertAndSendToUser(
                    request.getPlayerId().toString(),
                    "/queue/errors",
                    ex.getMessage()
            );
        }
    }
}
