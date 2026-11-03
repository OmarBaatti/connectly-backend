package com.connectly.live;

import com.connectly.config.CorsProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Opens {@code /ws} to the same browser origins that may call the REST API. */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class LiveConfig implements WebSocketConfigurer {

    private final LiveSocketHandler handler;
    private final CorsProperties cors;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws").setAllowedOrigins(cors.allowedOrigins().toArray(String[]::new));
    }
}
