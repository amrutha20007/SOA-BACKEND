package com.bibliotech.book.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Allows a request only when it carries the shared key that other microservices send. */
@Component
public class InternalApiGuard {

    public static final String HEADER = "X-Internal-Key";

    private final byte[] apiKey;

    public InternalApiGuard(@Value("${bibliotech.internal.api-key}") String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("bibliotech.internal.api-key must be configured");
        }
        this.apiKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    public AuthorizationManager<RequestAuthorizationContext> internalOnly() {
        return (authentication, context) -> {
            String sent = context.getRequest().getHeader(HEADER);
            return new AuthorizationDecision(sent != null
                    && MessageDigest.isEqual(apiKey, sent.getBytes(StandardCharsets.UTF_8)));
        };
    }
}
