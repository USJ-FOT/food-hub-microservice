package com.foodhub.apigateway.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class GatewayAccessDeniedHandler implements ServerAccessDeniedHandler {

    private final GatewaySecurityErrorWriter errorWriter;

    public GatewayAccessDeniedHandler(GatewaySecurityErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException denied) {
        return errorWriter.writeError(
                exchange,
                HttpStatus.FORBIDDEN,
                "Insufficient role permissions to access this resource"
        );
    }
}
