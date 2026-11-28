package com.bibliotech.rental.contract;

import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.client.FineClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.bibliotech.rental.dto.CalculateFineRequest;
import com.bibliotech.rental.dto.FineResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import feign.Feign;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Consumer side: the Feign clients must send and read exactly what the shared contracts describe. */
class FeignClientConsumerContractTest {

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final List<String> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private HttpServer stub;

    private <T> T clientFor(Class<T> type, JsonNode contract) throws IOException {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] reply = contract.at("/response/body").toString().getBytes(StandardCharsets.UTF_8);
        stub.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(contract.at("/response/status").asInt(), reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
        stub.start();
        return Feign.builder()
                .contract(new SpringMvcContract())
                .encoder((object, bodyType, template) -> {
                    try {
                        template.body(json.writeValueAsBytes(object), StandardCharsets.UTF_8);
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .decoder((response, returnType) ->
                        json.readValue(response.body().asInputStream(), json.constructType(returnType)))
                .target(type, "http://127.0.0.1:" + stub.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        if (stub != null) {
            stub.stop(0);
        }
    }

    @Test
    void bookClientFollowsAvailabilityContract() throws IOException {
        JsonNode contract = json.readTree(new File("../contracts/book-availability.json"));

        AvailabilityResponse response = clientFor(BookClient.class, contract).checkAvailability(1L);

        assertThat(requests).containsExactly("GET " + contract.at("/request/path").asText());
        assertThat(response.getAvailableCopies()).isEqualTo(5);
        assertThat(response.isAvailable()).isTrue();
    }

    @Test
    void fineClientFollowsCalculateContract() throws IOException {
        JsonNode contract = json.readTree(new File("../contracts/fine-calculate.json"));

        FineResponse response = clientFor(FineClient.class, contract)
                .calculateFine(new CalculateFineRequest(501L, "S1", "asha", 4));

        assertThat(requests).containsExactly("POST " + contract.at("/request/path").asText());
        assertThat(json.readTree(bodies.get(0))).isEqualTo(contract.at("/request/body"));
        assertThat(response.getAmount()).isEqualByComparingTo("40.00");
        assertThat(response.getStatus()).isEqualTo("UNPAID");
    }
}
