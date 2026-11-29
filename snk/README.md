# Enterprise Academic Resource & Circulation Management Platform
### Client: Bibliotech Circulation Systems
**Course**: 24SDCS03R - SOA Programming & Microservices | **Project Code**: PS021  
**Institution**: Koneru Lakshmaiah Education Foundation (KL University), Department of CSE

---

## 👥 Project Team & Contributors

| Member Name | Student ID |
|:---|:---|
| **D.C.S. Amrutha** | `2400030841` |
| **A. Pranathi** | `2400031619` |
| **A. Priyanka** | `2400032520` |

---

## 🏛️ System Architecture

```
                                  +---------------------------------------+
                                  |         Web Frontend Client           |
                                  |   (Modern Glassmorphic SPA / HTML5)   |
                                  +---------------------------------------+
                                                     |
                                                     | HTTP + Bearer JWT
                                                     v
                                  +---------------------------------------+
                                  |     Spring Cloud API Gateway          |
                                  |             (:8080)                   |
                                  |  - Reactive JWT Token Verification    |
                                  |  - Load-Balanced Microservice Routing |
                                  |  - Header Mutation (X-User-Role/Name) |
                                  +---------------------------------------+
                                          |           |           |
               +--------------------------+           |           +---------------------------+
               |                                      |                                       |
               v                                      v                                       v
    +--------------------+                 +--------------------+                  +--------------------+
    |    auth-service    |                 |    book-service    |                  |    fine-service    |
    |      (:8081)       |                 |      (:8082)       |                  |      (:8084)       |
    | - BCrypt Hashing   |                 | - Catalog CRUD     |                  | - Penalty Engine   |
    | - JWT Generation   |                 | - Stock Counters   |                  | - Rate Math        |
    | - Seeded Accounts  |                 | - Availability API |                  | - Payment Ledger   |
    +--------------------+                 +--------------------+                  +--------------------+
               ^                                      ^                                       ^
               |                                      | OpenFeign                             | OpenFeign
               |                                      | Restock / Decrement                   | Calculate Fine
               |                                      +-------------------+                   |
               |                                                          |                   |
               |                                               +--------------------+         |
               |                                               |   rental-service   |---------+
               |                                               |      (:8083)       |
               |                                               | - Duplicate Guard  |
               |                                               | - Issue / Return   |
               |                                               | - Feign Client     |
               |                                               +--------------------+
               |                                                          |
               +----------------------------------------------------------+
                                              |
                                              | Heartbeat & Registry
                                              v
                                  +---------------------------------------+
                                  |     Netflix Eureka Server             |
                                  |             (:8761)                   |
                                  |  - Dynamic Microservice Discovery     |
                                  |  - Centralized Service Topology       |
                                  +---------------------------------------+
```

---

## 🔑 Pre-Seeded Accounts (Zero-Setup Ready)

| Role | Username | Password | Full Name / Identity | Features Accessible |
|:---|:---|:---|:---|:---|
| **STUDENT** | `2400030841` | `pass123` | D.C.S. Amrutha | Catalog, Borrow Book, My Loans, Return Book, Pay Fines |
| **LIBRARIAN** | `librarian` | `lib123` | Chief Librarian | Add Books, Master Circulation Records, Overdue Books Audit |
| **ADMIN** | `admin` | `admin123` | Platform Administrator | Add Books, Delete Books, Master Fines Ledger, Full Privileges |
| **STUDENT** | `student` | `student123` | Demo Student | Used by the Postman collection |

> **Note**: The frontend dashboard also includes a **"Quick Demo Login"** dropdown menu to switch between any of these accounts in 1 click!

---

## 🔖 Smart Book Reservation and Waitlist

- A student can reserve a book only when no copy is free. The queue is first come, first served.
- When a copy is returned, the longest-waiting student's reservation becomes `READY` and the copy is held for them.
- Others cannot borrow a held copy. Borrowing it marks the reservation `FULFILLED`.
- Cancelling a `READY` reservation passes the copy to the next student. Duplicate reservations are rejected.

Statuses: `WAITING` → `READY` → `FULFILLED`, or `CANCELLED`. The feature lives in `rental-service` (table `bibliotech_rentals.reservations`).

| Method | Path | Who | Result |
|:---|:---|:---|:---|
| `POST` | `/api/reservations` `{"bookId":1}` | Student | 201; 409 if available, duplicate or already borrowed; 400; 404 |
| `GET` | `/api/reservations/my` | Logged in | Own reservations with queue position |
| `GET` | `/api/reservations/{id}` | Owner or staff | One reservation; 403; 404 |
| `GET` | `/api/reservations/book/{bookId}` | Librarian, Admin | Waiting list of a book |
| `DELETE` | `/api/reservations/{id}` | Owner or staff | Cancel; 409 if already closed |

Known limits: a held copy does not expire, and concurrent updates are not locked across multiple rental-service instances.

---

## 🚀 How to Run the Platform

### Secrets (needed once)
Copy `secrets.properties.example` to `secrets.properties` and fill in your own values. It is ignored by Git.

### Local run (Spring Tool Suite)
Requires Java 21 and MySQL on port 3306. Import the Maven projects, then start `eureka-server`, `auth-service`, `book-service` (twice, the second with `-Dserver.port=8085`), `fine-service`, `rental-service`, `api-gateway`. Open `frontend/index.html`. API: `http://localhost:8080`.

### Docker
Requires Docker Desktop only (Maven runs inside the image build). On Windows double-click `deploy\1_RUN_DOCKER.bat`, or run:

```bash
docker compose --env-file secrets.properties up -d --build
```

| Address | Use |
|:---|:---|
| http://localhost:9000 | Web page (nginx, forwards `/api` to the gateway) |
| http://localhost:9080 | API Gateway |
| http://localhost:9761 | Eureka dashboard |

MySQL data is kept in the volume `bibliotech-mysql-data`. Containers have health checks and run on the private network `bibliotech-net`.

### Terraform (Azure)
`terraform/` describes a resource group, virtual network, subnet, network security group, public IP, network interface and one Linux VM that runs the same Compose file. Only ports 80 and 8080 are opened, and only to `allowed_cidr`.

```bash
cd terraform
terraform init
terraform validate
terraform plan -var "allowed_cidr=YOUR.PUBLIC.IP/32"
```

`terraform apply` creates paid resources. State files and `*.tfvars` are ignored by Git.

**Cloud deployment status:** not deployed. There is no public URL yet.

---

## 🧪 Testing

- JUnit 5, AssertJ, Mockito and Spring Boot Test: unit, integration (H2) and JSON contract tests. Run `mvn test` in the project folder.
- Postman: import `postman/BIBLIOTECH_FINAL_REVIEW.postman_collection.json` and run folders in order.

---

## 📡 API Gateway Endpoints Reference

All requests route through `http://localhost:8080`:

| Service | HTTP Method | Route / Path | Role Required | Description |
|:---|:---|:---|:---|:---|
| **Auth** | `POST` | `/api/auth/login` | *Public* | Authenticates credentials and issues Bearer JWT |
| **Auth** | `POST` | `/api/auth/register` | *Public* | Registers a new student account |
| **Auth** | `GET` | `/api/auth/validate` | *Public* | Validates active JWT token |
| **Auth** | `POST` | `/api/auth/refresh` | Authenticated | Issues a new JWT from a valid Bearer token |
| **Books** | `GET` | `/api/books` | *Public* | List books with search, category, and branch filters |
| **Books** | `GET` | `/api/books/{id}` | *Public* | Retrieve book details |
| **Books** | `GET` | `/api/books/{id}/availability` | *Public* | Real-time copy availability check |
| **Books** | `POST` | `/api/books` | `LIBRARIAN`, `ADMIN` | Add new book to institutional inventory |
| **Books** | `PUT` | `/api/books/{id}` | `LIBRARIAN`, `ADMIN` | Update book title or copy count |
| **Books** | `DELETE` | `/api/books/{id}` | `LIBRARIAN`, `ADMIN` | Remove book title |
| **Rentals** | `POST` | `/api/rentals/borrow` | `STUDENT` | Borrow a book (enforces duplicate prevention & stock) |
| **Rentals** | `POST` | `/api/rentals/{id}/return` | Authenticated | Return book (restocks book and triggers fine if overdue) |
| **Rentals** | `GET` | `/api/rentals/my-rentals` | `STUDENT` | List active and returned loans for current student |
| **Rentals** | `GET` | `/api/rentals` | `LIBRARIAN`, `ADMIN` | View all circulation records campus-wide |
| **Rentals** | `GET` | `/api/rentals/overdue` | `LIBRARIAN`, `ADMIN` | Audit report of all overdue loans |
| **Rentals** | `POST` | `/api/rentals/{id}/simulate-overdue` | Authenticated | Demo tool: backdates loan due date to test fine math |
| **Fines** | `GET` | `/api/fines/my-fines` | `STUDENT` | List student penalties and outstanding balance |
| **Fines** | `PUT` | `/api/fines/{id}/pay` | `STUDENT` | Settle fine and mark as `PAID` |
| **Fines** | `GET` | `/api/fines` | `LIBRARIAN`, `ADMIN` | Master institutional fines ledger |

---

## 🎯 Step-by-Step Evaluation & Grading Guide

Follow this quick walkthrough to demonstrate all required features:

1. **Verify Service Discovery**:
   - Open `http://localhost:8761`. You will see `API-GATEWAY`, `AUTH-SERVICE`, `BOOK-SERVICE`, `RENTAL-SERVICE`, and `FINE-SERVICE` registered.

2. **Open Web Frontend**:
   - Open `frontend/index.html`. Notice the live green indicators for Gateway (:8080) and Eureka (:8761).

3. **Login as Student (D.C.S. Amrutha)**:
   - Click **Quick Demo Login** -> Select **D.C.S. Amrutha (2400030841)**.

4. **Borrow a Book**:
   - Find *"Building Microservices"* in the catalog.
   - Click **Borrow Book**. The available copies immediately decrease from 5 to 4.
   - Switch to the **My Active Loans** tab: The loan appears with status `ACTIVE LOAN` and a due date 14 days in the future.

5. **Test Duplicate Borrow Prevention**:
   - Go back to the **Book Catalog** tab and attempt to borrow *"Building Microservices"* again.
   - The platform rejects the request with an error:  
     `"DUPLICATE BORROW PROHIBITED: Student already has an active loan for this book!"` (HTTP 409 Conflict).

6. **Test Overdue Penalty Calculation (OpenFeign In Action)**:
   - In the **My Active Loans** tab, click **Simulate Overdue** on the active loan.
   - The loan card updates to an alert state: `OVERDUE` (5 days past due).
   - Click **Return Book**.
   - The system restocks the inventory back to 5 copies in `book-service`, calls `fine-service` via OpenFeign, and assesses a penalty:  
     $5\text{ days} \times ₹10 = \mathbf{₹50.00}$.

7. **Pay the Fine**:
   - Switch to the **Fines & Late Fees** tab.
   - The ₹50.00 fine appears under Outstanding Balance.
   - Click **Pay ₹50.00**. The fine is marked as `PAID` and the balance clears to ₹0.00.

8. **Test Staff Circulation Controls**:
   - Click **Quick Demo Login** -> Select **Chief Librarian** (`librarian / lib123`).
   - Notice the **Circulation Desk (Staff)** tab is now unlocked.
   - View campus-wide circulation records, inspect the overdue audit report, and view the institutional fines ledger.
   - Click **Add New Book** to expand institutional inventory.
