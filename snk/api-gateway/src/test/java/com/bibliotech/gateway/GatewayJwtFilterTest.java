package com.bibliotech.gateway;

import com.bibliotech.gateway.filter.JwtAuthenticationFilter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayJwtFilterTest {

    private static final String SECRET = "test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234";
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(SECRET);
    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
    private final GatewayFilterChain chain = exchange -> {
        forwarded.set(exchange);
        return Mono.empty();
    };

    private static String token(long lifetimeMs) {
        return "Bearer " + Jwts.builder().subject("asha").claim("role", "STUDENT")
                .expiration(new Date(System.currentTimeMillis() + lifetimeMs))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private MockServerWebExchange run(MockServerHttpRequest.BaseBuilder<?> request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request.build());
        filter.filter(exchange, chain).block();
        return exchange;
    }

    @Test
    void missingTokenIsRejected() {
        assertThat(run(MockServerHttpRequest.get("/api/rentals/my-rentals")).getResponse().getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forwarded.get()).isNull();
    }

    @Test
    void invalidTokenIsRejected() {
        assertThat(run(MockServerHttpRequest.get("/api/fines/my-fines").header("Authorization", "Bearer junk"))
                .getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredTokenIsRejected() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/rentals/my-rentals")
                .header("Authorization", token(-60_000)));

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("Token has expired");
    }

    @Test
    void validTokenIsForwardedAndFakeHeadersAreReplaced() {
        run(MockServerHttpRequest.get("/api/rentals/my-rentals").header("Authorization", token(60_000))
                .header("X-User-Role", "ADMIN").header("X-Internal-Key", "guess"));

        assertThat(forwarded.get().getRequest().getHeaders().get("X-User-Role")).containsExactly("STUDENT");
        assertThat(forwarded.get().getRequest().getHeaders().containsKey("X-Internal-Key")).isFalse();
    }

    @Test
    void internalEndpointsAreClosedToOutsideCallers() {
        assertThat(run(MockServerHttpRequest.post("/api/books/1/decrement").header("Authorization", token(60_000)))
                .getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void bookCatalogueIsPublic() {
        run(MockServerHttpRequest.get("/api/books"));

        assertThat(forwarded.get()).isNotNull();
    }
}
