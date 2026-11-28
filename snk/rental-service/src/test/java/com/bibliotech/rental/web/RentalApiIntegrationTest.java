package com.bibliotech.rental.web;

import com.bibliotech.rental.TestTokens;
import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.client.FineClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.bibliotech.rental.dto.FineResponse;
import com.jayway.jsonpath.JsonPath;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rentalit;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class RentalApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private BookClient books;

    @MockBean
    private FineClient fines;

    private final String librarian = TestTokens.bearer("librarian", "LIBRARIAN");

    private org.springframework.test.web.servlet.ResultActions borrow(String user, long bookId) throws Exception {
        when(books.checkAvailability(bookId)).thenReturn(new AvailabilityResponse(bookId, "Book", 2, 2, true));
        return mvc.perform(post("/api/rentals/borrow").header("Authorization", TestTokens.bearer(user, "STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + bookId + "}"));
    }

    @Test
    void borrowThenDuplicateBorrowIsBlocked() throws Exception {
        borrow("asha", 101).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ISSUED"));
        verify(books).decrementCopies(101L);
        borrow("asha", 101).andExpect(status().isConflict());
    }

    @Test
    void missingTokenReturns401() throws Exception {
        mvc.perform(get("/api/rentals/my-rentals")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentCannotSeeAllLoans() throws Exception {
        mvc.perform(get("/api/rentals").header("Authorization", TestTokens.bearer("asha", "STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void overdueReportListsLoanUntilReturnedAndFineIsRaised() throws Exception {
        String body = borrow("ravi", 202).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.id");
        String inReport = "$[?(@.id==" + id + ")]";

        mvc.perform(post("/api/rentals/" + id + "/simulate-overdue").param("days", "5").header("Authorization", librarian))
                .andExpect(status().isOk());
        mvc.perform(get("/api/rentals/overdue").header("Authorization", librarian))
                .andExpect(status().isOk()).andExpect(jsonPath(inReport).isNotEmpty());

        FineResponse fine = new FineResponse();
        fine.setId(9L);
        fine.setAmount(new BigDecimal("50.00"));
        fine.setStatus("UNPAID");
        when(fines.calculateFine(any())).thenReturn(fine);

        mvc.perform(post("/api/rentals/" + id + "/return").header("Authorization", TestTokens.bearer("ravi", "STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fineAmount").value(50.0));
        verify(books).incrementCopies(202L);
        mvc.perform(get("/api/rentals/overdue").header("Authorization", librarian))
                .andExpect(jsonPath(inReport).isEmpty());
    }
}
