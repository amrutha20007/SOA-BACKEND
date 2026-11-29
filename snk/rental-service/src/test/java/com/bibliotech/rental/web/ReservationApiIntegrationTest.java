package com.bibliotech.rental.web;

import com.bibliotech.rental.TestTokens;
import com.bibliotech.rental.client.BookClient;
import com.bibliotech.rental.client.FineClient;
import com.bibliotech.rental.dto.AvailabilityResponse;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Whole reservation workflow through HTTP, security and a real (H2) database. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reservationit;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "bibliotech.jwt.secret=test-only-jwt-secret-test-only-jwt-secret-test-only-jwt-secret-1234",
        "bibliotech.internal.api-key=test-internal-key"
})
@AutoConfigureMockMvc
class ReservationApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private BookClient books;

    @MockBean
    private FineClient fines;

    private final String librarian = TestTokens.bearer("librarian", "LIBRARIAN");

    private void stock(long bookId, int available) {
        AvailabilityResponse response = new AvailabilityResponse(bookId, "Book", available, 1, available > 0);
        when(books.checkAvailability(bookId)).thenReturn(response);
        when(books.incrementCopies(bookId)).thenReturn(response);
    }

    private String student(String name) {
        return TestTokens.bearer(name, "STUDENT");
    }

    private ResultActions borrow(String user, long bookId) throws Exception {
        return mvc.perform(post("/api/rentals/borrow").header("Authorization", student(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + bookId + "}"));
    }

    private ResultActions reserve(String user, long bookId) throws Exception {
        return mvc.perform(post("/api/reservations").header("Authorization", student(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":" + bookId + "}"));
    }

    private int id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void returnedBookGoesToTheFirstStudentInTheQueue() throws Exception {
        stock(501, 1);
        int loan = id(borrow("owner", 501).andExpect(status().isCreated()));
        stock(501, 0);

        int first = id(reserve("first", 501).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.queuePosition").value(1)));
        int second = id(reserve("second", 501).andExpect(jsonPath("$.queuePosition").value(2)));
        reserve("first", 501).andExpect(status().isConflict());

        stock(501, 1); // the copy is back after the return
        mvc.perform(post("/api/rentals/" + loan + "/return").header("Authorization", student("owner")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/reservations/" + first).header("Authorization", student("first")))
                .andExpect(jsonPath("$.status").value("READY"));
        mvc.perform(get("/api/reservations/" + second).header("Authorization", student("second")))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.queuePosition").value(1));

        borrow("second", 501).andExpect(status().isConflict()); // cannot jump the queue
        borrow("first", 501).andExpect(status().isCreated());
        mvc.perform(get("/api/reservations/my").header("Authorization", student("first")))
                .andExpect(jsonPath("$[0].status").value("FULFILLED"));
    }

    @Test
    void cancellingAReadyReservationPassesTheCopyOn() throws Exception {
        stock(502, 0);
        int first = id(reserve("anu", 502).andExpect(status().isCreated()));
        int second = id(reserve("bala", 502).andExpect(status().isCreated()));
        stock(502, 1);

        mvc.perform(delete("/api/reservations/" + first).header("Authorization", student("bala")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reservations/book/502").header("Authorization", librarian))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        reserve("chitra", 502).andExpect(status().isCreated()); // the only copy goes to "anu"

        mvc.perform(delete("/api/reservations/" + first).header("Authorization", student("anu")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/reservations/" + second).header("Authorization", student("bala")))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void reservationRequestsAreValidatedAndSecured() throws Exception {
        stock(503, 2);
        reserve("devi", 503).andExpect(status().isConflict()); // copies are available
        mvc.perform(post("/api/reservations").header("Authorization", student("devi"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reservations/my")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/reservations/book/503").header("Authorization", student("devi")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reservations/999999").header("Authorization", student("devi")))
                .andExpect(status().isNotFound());
    }
}
