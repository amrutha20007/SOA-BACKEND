# BIBLIOTECH - Review 2 Demo Guide

## Before the reviewer comes (2 minutes)
- Spring Tool Suite: all services running (Boot Dashboard shows green arrows). Book Service runs twice: 8082 and 8085.
- Browser: http://localhost:8761 (Eureka).
- Postman: collection "BIBLIOTECH – REVIEW 2", environment "BIBLIOTECH R2 Local" selected (top right).
- MySQL Workbench, PowerPoint file, GitHub page.

**If the services are stopped:** open Spring Tool Suite (workspace `Desktop\soa-project`). In Boot Dashboard start eureka-server, auth, book, fine, rental, gateway. For the second Book Service: Run > Run Configurations > Spring Boot App > "book-service - BookServiceApplication (1)" > Run. Wait 1-2 minutes.

**Run Postman folders in order.** Later requests use values saved by earlier ones. After a fresh start, run folder 01 first. Folder 14 ends by deleting the demo book, so run folder 06 again before repeating 07-14.

## Demo steps

| # | Open / click | Show | Say | Expected |
|---|---|---|---|---|
| 0 | PPT slides 1-12 | Slides | Use the speaker notes | 5-6 minutes |
| A | Spring Tool Suite, Boot Dashboard | Running services | "These are our six components. Book Service runs twice." | Green arrows |
| B | Browser, Eureka | Instances table | "Services register here. Book Service is UP (2)." | 8082 and 8085 |
| 1 | Postman 01 > Send 1.1, 1.2, 1.3 | Token in response | "Login returns a JWT. Postman saves it automatically." | 200 |
| 1b | 1.4, 1.5 | Error body | "Wrong password and blank data are rejected." | 401, 400 |
| 2 | 02 > 2.1, 2.2 | Response | "A valid token is accepted." | 200 |
| 3 | 03 > 3.1, 3.2 | Message | "An invalid or missing token is rejected." | 401 |
| 4 | 04 > 4.1 | Message | "This token expired one minute ago." | 401, Token has expired |
| 5 | 05 > 5.1-5.4 | Status codes | "A student cannot use staff APIs. That is authorization." | 403, 200, 403, 200 |
| 6 | 06 > 6.1-6.8 | Create, read, update, delete | "Full CRUD with duplicate and input checks." | 201, 200, 200, 409, 400, 201, 204, 404 |
| 7 | 07 > 7.1, 7.2 | Copies, then loan | "The student borrows the book." | 200, 201 |
| 8 | 08 > 8.1 | availableCopies | "Stock went down by one through OpenFeign." | one less |
| 9 | 09 > 9.1-9.4 | 409, overdue list | "Duplicate borrow is blocked. The demo helper makes the loan 5 days late." | 409, 404, 200, loan listed |
| 10 | 10 > 10.1-10.3 | fineAmount | "Return creates a fine: 5 days x 10 = 50." | 200 (50), 409, loan removed |
| 11 | 11 > 11.1 | availableCopies | "Stock is restored." | original number |
| 12 | 12 > 12.1-12.3 | status PAID | "The student pays. Paying twice is blocked." | 200, PAID, 409 |
| 13 | 13 > 13.1, then Tests tab of the response | Port counts | "Ten requests were shared by two instances." | 8082: 5, 8085: 5 (about equal) |
| 14 | 14 > 14.1-14.8 | 403s | "Internal APIs cannot be called from outside." | 403..., 400, 204 |
| C | MySQL Workbench | `SELECT * FROM bibliotech_rentals.rentals ORDER BY id DESC;` and `SELECT * FROM bibliotech_fines.fines ORDER BY id DESC;` (if a table name differs, double-click it in the left panel) | "The records are stored in separate databases." | RETURNED loan, PAID fine |
| D | STS Console of test run, or Run Configurations > Maven Build > "BIBLIOTECH Review 2 Tests" > Run | BUILD SUCCESS | "59 unit, integration and contract tests." | about 1.5 minutes |
| E | STS / GitHub | branch review-2 | "These are our Review 2 changes." | commits visible |

## Short answers
- **JWT expiration:** every token has an expiry time (24 hours here). After that it is rejected with 401 and the user logs in again.
- **Authentication vs authorization:** authentication = who you are (401 if it fails). Authorization = what you may do (403).
- **API Gateway:** the single entry point. It checks the token and routes to the right service.
- **Eureka:** a directory where services register, so they are found by name instead of fixed address.
- **OpenFeign:** lets one service call another by writing a Java interface.
- **Inter-service communication:** Rental calls Book (availability, stock) and Fine (late fee) over HTTP, with the user token and an internal key.
- **Load balancing:** sharing requests between copies of a service. We use Spring Cloud LoadBalancer, round robin.
- **Unit testing:** checks one class alone, with dependencies replaced by mocks.
- **Integration testing:** starts the application and checks the parts together; we use H2, an in-memory database.
- **Contract testing:** checks that provider and consumer agree on the JSON fields. Ours are simple shared JSON files, not Pact or Spring Cloud Contract.
- **JUnit and AssertJ:** JUnit runs the tests; AssertJ writes readable checks such as `assertThat(x).isEqualTo(y)`.
- **Positive and negative testing:** correct input should work; wrong input should be rejected properly.
- **Improvements after Review 1:** internal API protection, secrets out of config, overdue report fixed, correct status codes, 59 tests, two Book Service instances, branch review-2.
- **What is not done?** Old secrets remain in Git history, demo passwords are simple, CORS is open, stock update is not locked across instances.
