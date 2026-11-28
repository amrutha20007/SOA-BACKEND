package com.bibliotech.fine.web;

import com.bibliotech.fine.TestTokens;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fineit;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class FineApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private static String request(long rentalId, int days) {
        return "{\"rentalId\":" + rentalId + ",\"studentId\":\"S1\",\"studentUsername\":\"asha\",\"overdueDays\":" + days + "}";
    }

    private int createFine(long rentalId) throws Exception {
        String body = mvc.perform(post("/api/fines/calculate").header("X-Internal-Key", "test-internal-key")
                        .contentType(MediaType.APPLICATION_JSON).content(request(rentalId, 4)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(40.0))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void studentCannotCreateFineDirectly() throws Exception {
        mvc.perform(post("/api/fines/calculate").header("Authorization", TestTokens.bearer("asha", "STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(request(900, 4)))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerPaysFineOnceOnly() throws Exception {
        int id = createFine(901);
        String owner = TestTokens.bearer("asha", "STUDENT");
        mvc.perform(put("/api/fines/" + id + "/pay").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(put("/api/fines/" + id + "/pay").header("Authorization", owner)).andExpect(status().isConflict());
    }

    @Test
    void anotherStudentCannotPayTheFine() throws Exception {
        int id = createFine(902);
        mvc.perform(put("/api/fines/" + id + "/pay").header("Authorization", TestTokens.bearer("ravi", "STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownFineReturns404() throws Exception {
        mvc.perform(put("/api/fines/999999/pay").header("Authorization", TestTokens.bearer("lib", "LIBRARIAN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void studentCannotListAllFines() throws Exception {
        mvc.perform(get("/api/fines").header("Authorization", TestTokens.bearer("asha", "STUDENT")))
                .andExpect(status().isForbidden());
    }
}
