package com.bibliotech.auth.web;

import com.bibliotech.auth.TestTokens;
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
        "spring.datasource.url=jdbc:h2:mem:authit;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234"
})
@AutoConfigureMockMvc
class AuthApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private org.springframework.test.web.servlet.ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void successfulLoginReturnsToken() throws Exception {
        login("student", "student123").andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void wrongPasswordReturns401() throws Exception {
        login("student", "wrong").andExpect(status().isUnauthorized());
    }

    @Test
    void blankLoginReturns400() throws Exception {
        login("", "").andExpect(status().isBadRequest());
    }

    @Test
    void invalidTokenValidationReturns401() throws Exception {
        mvc.perform(get("/api/auth/validate").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profileWithoutTokenReturns401() throws Exception {
        mvc.perform(get("/api/auth/profile").param("username", "student")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentCannotReadAnotherProfile() throws Exception {
        mvc.perform(get("/api/auth/profile").param("username", "admin")
                        .header("Authorization", TestTokens.bearer("student", "STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownProfileNeverShowsPassword() throws Exception {
        String body = mvc.perform(get("/api/auth/profile").param("username", "student")
                        .header("Authorization", TestTokens.bearer("student", "STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("student").doesNotContain("password");
    }
}
