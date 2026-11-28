package com.bibliotech.fine.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.File;

/** Provider side: Fine Service must accept the request and return the shape that Rental Service expects. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:finecontract;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class FineCalculateProviderContractTest {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void calculateFineMatchesContract() throws Exception {
        JsonNode contract = json.readTree(new File("../contracts/fine-calculate.json"));

        String body = mvc.perform(post(contract.at("/request/path").asText())
                        .header("X-Internal-Key", "test-internal-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contract.at("/request/body").toString()))
                .andExpect(status().is(contract.at("/response/status").asInt()))
                .andReturn().getResponse().getContentAsString();

        JsonNode actual = json.readTree(body);
        contract.at("/response/body").fieldNames()
                .forEachRemaining(field -> assertThat(actual.has(field)).as("field %s", field).isTrue());
        assertThat(actual.get("amount").asDouble()).isEqualTo(40.0);
        assertThat(actual.get("status").asText()).isEqualTo("UNPAID");
    }
}
