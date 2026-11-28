package com.bibliotech.book.contract;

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

/** Provider side: Book Service must answer in the shape that Rental Service expects. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bookcontract;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class BookAvailabilityProviderContractTest {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void availabilityResponseMatchesContract() throws Exception {
        JsonNode contract = json.readTree(new File("../contracts/book-availability.json"));

        String body = mvc.perform(get(contract.at("/request/path").asText()))
                .andExpect(status().is(contract.at("/response/status").asInt()))
                .andReturn().getResponse().getContentAsString();

        JsonNode actual = json.readTree(body);
        JsonNode expected = contract.at("/response/body");
        expected.fieldNames().forEachRemaining(field -> {
            assertThat(actual.has(field)).as("field %s", field).isTrue();
            assertThat(actual.get(field).getNodeType()).as("type of %s", field)
                    .isEqualTo(expected.get(field).getNodeType());
        });
    }
}
