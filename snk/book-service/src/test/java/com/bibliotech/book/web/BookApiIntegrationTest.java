package com.bibliotech.book.web;

import com.bibliotech.book.TestTokens;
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
        "spring.datasource.url=jdbc:h2:mem:bookit;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class BookApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private final String librarian = TestTokens.bearer("librarian", "LIBRARIAN");
    private final String student = TestTokens.bearer("student", "STUDENT");

    private static String book(String isbn, int copies) {
        return "{\"title\":\"Test Book\",\"author\":\"A\",\"isbn\":\"" + isbn
                + "\",\"category\":\"Test\",\"totalCopies\":" + copies + ",\"branch\":\"Main\"}";
    }

    private int create(String isbn) throws Exception {
        String body = mvc.perform(post("/api/books").header("Authorization", librarian)
                        .contentType(MediaType.APPLICATION_JSON).content(book(isbn, 3)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void librarianCanCreateReadUpdateAndDelete() throws Exception {
        int id = create("CRUD-1");
        mvc.perform(get("/api/books/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.availableCopies").value(3));
        mvc.perform(put("/api/books/" + id).header("Authorization", librarian)
                        .contentType(MediaType.APPLICATION_JSON).content(book("CRUD-1", 5)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalCopies").value(5));
        mvc.perform(delete("/api/books/" + id).header("Authorization", librarian)).andExpect(status().isNoContent());
        mvc.perform(get("/api/books/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void studentCannotCreateBook() throws Exception {
        mvc.perform(post("/api/books").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(book("ROLE-1", 1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingTokenReturns401() throws Exception {
        mvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(book("ROLE-2", 1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenReturns401WithReason() throws Exception {
        mvc.perform(delete("/api/books/1").header("Authorization", TestTokens.expired("librarian", "LIBRARIAN")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Token has expired"));
    }

    @Test
    void invalidInputReturns400() throws Exception {
        mvc.perform(post("/api/books").header("Authorization", librarian)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateIsbnReturns409() throws Exception {
        create("DUP-1");
        mvc.perform(post("/api/books").header("Authorization", librarian)
                        .contentType(MediaType.APPLICATION_JSON).content(book("DUP-1", 1)))
                .andExpect(status().isConflict());
    }

    @Test
    void studentCannotChangeStockDirectly() throws Exception {
        int id = create("INT-1");
        mvc.perform(post("/api/books/" + id + "/decrement").header("Authorization", student))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/books/" + id)).andExpect(jsonPath("$.availableCopies").value(3));
    }

    @Test
    void internalServiceKeyCanChangeStock() throws Exception {
        int id = create("INT-2");
        mvc.perform(post("/api/books/" + id + "/decrement").header("X-Internal-Key", "test-internal-key"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableCopies").value(2));
        mvc.perform(post("/api/books/" + id + "/increment").header("X-Internal-Key", "test-internal-key"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableCopies").value(3));
    }
}
