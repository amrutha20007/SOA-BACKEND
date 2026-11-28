package com.bibliotech.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteLocator;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234"
})
class GatewayRoutingTest {

    @Autowired
    private RouteLocator routes;

    @Test
    void everyServiceHasALoadBalancedRoute() {
        Map<String, String> uris = routes.getRoutes().collectList().block().stream()
                .collect(Collectors.toMap(route -> route.getId(), route -> route.getUri().toString()));

        assertThat(uris).containsEntry("auth-service", "lb://auth-service")
                .containsEntry("book-service", "lb://book-service")
                .containsEntry("rental-service", "lb://rental-service")
                .containsEntry("fine-service", "lb://fine-service");
    }
}
