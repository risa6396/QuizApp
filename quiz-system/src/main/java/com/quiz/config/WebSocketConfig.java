package com.quiz.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.*;

/**
 * STOMP over WebSocket (with SockJS fallback) configuration.
 *
 * Topic layout:
 *   /topic/room/{code}/question         -> new question broadcast to all players
 *   /topic/room/{code}/question-closed  -> answer window closed + correct answer
 *   /topic/room/{code}/leaderboard      -> live leaderboard updates
 *   /topic/room/{code}/state            -> room lifecycle events (started/finished/player-joined)
 *
 * Client -> server destinations (prefixed with /app):
 *   /app/room/{code}/answer             -> submit an answer
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .withSockJS();
        registry.addEndpoint("/ws-native")
                .setAllowedOriginPatterns("*");
    }
}
