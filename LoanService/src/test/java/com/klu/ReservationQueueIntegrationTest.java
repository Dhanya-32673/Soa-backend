package com.klu;

import com.klu.dto.ReservationResponse;
import com.klu.entity.BookReservation;
import com.klu.entity.Loan;
import com.klu.entity.NotificationStatus;
import com.klu.entity.ReservationPriority;
import com.klu.entity.ReservationStatus;
import com.klu.repository.BookQueueLockRepository;
import com.klu.repository.BookReservationRepository;
import com.klu.repository.LoanRepository;
import com.klu.repository.ReservationNotificationRepository;
import com.klu.security.UserPrincipal;
import com.klu.service.LoanService;
import com.klu.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class ReservationQueueIntegrationTest {

    @TestConfiguration
    static class TestRestTemplateConfig {
        @Bean
        public RestTemplate restTemplate() {
            return new RestTemplate();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private LoanService loanService;

    @Autowired
    private BookReservationRepository reservationRepository;

    @Autowired
    private ReservationNotificationRepository notificationRepository;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BookQueueLockRepository lockRepository;

    @Autowired
    private RestTemplate restTemplate;

    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        reservationRepository.deleteAll();
        loanRepository.deleteAll();
        lockRepository.deleteAll();
        mockServer = MockRestServiceServer.bindTo(restTemplate).ignoreExpectOrder(true).build();
    }

    private String createToken(Long userId, String username, String role) {
        java.util.Date now = new java.util.Date();
        java.util.Date expiry = new java.util.Date(now.getTime() + 3600000);
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                "bibliotechSuperSecretKeyForJWT2026ChangeThisBeforeSubmission".getBytes()
        );
        return "Bearer " + io.jsonwebtoken.Jwts.builder()
                .setSubject(username)
                .claim("userId", userId)
                .claim("role", role)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(key, io.jsonwebtoken.SignatureAlgorithm.HS256)
                .compact();
    }

    private void expectBookResponse(Long bookId, String title, int availableCopies) {
        String json = String.format(
                "{\"bookId\":%d,\"title\":\"%s\",\"author\":\"Author\",\"availableCopies\":%d}",
                bookId, title, availableCopies
        );
        mockServer.expect(requestTo("http://BOOKSERVICE/books/" + bookId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private void expectValidUser(Long userId) {
        String json = String.format("{\"userId\":%d,\"name\":\"User %d\",\"email\":\"u%d@klu.ac.in\"}", userId, userId, userId);
        mockServer.expect(requestTo("http://USERSERVICE/users/" + userId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("TEST 1 & Validation: Reserve unavailable book, reject available/nonexistent book & invalid user")
    void testReserveUnavailableAndNegativeValidations() throws Exception {
        String studentJwt = createToken(10L, "student_a", "STUDENT");

        // 1A: Book has available copies -> rejected with 409 Conflict
        expectBookResponse(10L, "Available Book", 2);
        mockMvc.perform(post("/reservations/10").header("Authorization", studentJwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("available copies")));
        mockServer.verify();
        mockServer.reset();

        // 1B: Nonexistent book -> 404 Not Found
        mockServer.expect(requestTo("http://BOOKSERVICE/books/9999"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(org.springframework.http.HttpStatus.NOT_FOUND));
        mockMvc.perform(post("/reservations/9999").header("Authorization", studentJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Book not found")));
        mockServer.verify();
        mockServer.reset();

        // 1C: Invalid user -> 404 Not Found
        expectBookResponse(11L, "Unavailable Book", 0);
        mockServer.expect(requestTo("http://USERSERVICE/users/10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(org.springframework.http.HttpStatus.NOT_FOUND));
        mockMvc.perform(post("/reservations/11").header("Authorization", studentJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("User not found")));
        mockServer.verify();
        mockServer.reset();

        // 1D: Valid unavailable book reservation -> 201 Created with WAITING status & queuePosition 1
        expectBookResponse(11L, "Cloud Native Java", 0);
        expectValidUser(10L);
        mockMvc.perform(post("/reservations/11").header("Authorization", studentJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookId").value(11))
                .andExpect(jsonPath("$.bookTitle").value("Cloud Native Java"))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.priority").value("STUDENT"))
                .andExpect(jsonPath("$.queuePosition").value(1))
                .andExpect(jsonPath("$.reservationNumber").exists());

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 2 & TEST 3: Two students FIFO ordering + Faculty priority preemption")
    void testQueueOrderingAndFacultyPriority() throws Exception {
        String s1Jwt = createToken(10L, "student_1", "STUDENT");
        String s2Jwt = createToken(11L, "student_2", "STUDENT");
        String f1Jwt = createToken(20L, "faculty_1", "FACULTY");

        expectBookResponse(20L, "Distributed Systems", 0);
        expectValidUser(10L);
        mockMvc.perform(post("/reservations/20").header("Authorization", s1Jwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.queuePosition").value(1));
        mockServer.verify();
        mockServer.reset();

        expectBookResponse(20L, "Distributed Systems", 0);
        expectValidUser(11L);
        mockMvc.perform(post("/reservations/20").header("Authorization", s2Jwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.queuePosition").value(2));
        mockServer.verify();
        mockServer.reset();

        // Faculty reserves -> preempts both students and jumps to #1
        expectBookResponse(20L, "Distributed Systems", 0);
        expectValidUser(20L);
        mockMvc.perform(post("/reservations/20").header("Authorization", f1Jwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value("FACULTY"))
                .andExpect(jsonPath("$.queuePosition").value(1));
        mockServer.verify();
        mockServer.reset();

        // Inspect queue -> faculty_1 (#1), student_1 (#2), student_2 (#3)
        expectBookResponse(20L, "Distributed Systems", 0);
        mockMvc.perform(get("/reservations/book/20/queue").header("Authorization", s1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.waitingCount").value(3))
                .andExpect(jsonPath("$.queue", hasSize(3)))
                .andExpect(jsonPath("$.queue[0].username").value("faculty_1"))
                .andExpect(jsonPath("$.queue[0].queuePosition").value(1))
                .andExpect(jsonPath("$.queue[0].priority").value("FACULTY"))
                .andExpect(jsonPath("$.queue[1].username").value("student_1"))
                .andExpect(jsonPath("$.queue[1].queuePosition").value(2))
                .andExpect(jsonPath("$.queue[2].username").value("student_2"))
                .andExpect(jsonPath("$.queue[2].queuePosition").value(3));

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 4: Cancel WAITING & READY_FOR_PICKUP reservations, recalculate & reassign queue")
    void testCancellationAndQueueRecalculation() throws Exception {
        String s1Jwt = createToken(10L, "student_1", "STUDENT");
        String s2Jwt = createToken(11L, "student_2", "STUDENT");
        String s3Jwt = createToken(12L, "student_3", "STUDENT");

        expectBookResponse(30L, "Compilers", 0);
        expectValidUser(10L);
        ReservationResponse r1 = reservationService.createReservation(30L, new UserPrincipal(10L, "student_1", "STUDENT"));
        mockServer.verify();
        mockServer.reset();

        expectBookResponse(30L, "Compilers", 0);
        expectValidUser(11L);
        ReservationResponse r2 = reservationService.createReservation(30L, new UserPrincipal(11L, "student_2", "STUDENT"));
        mockServer.verify();
        mockServer.reset();

        expectBookResponse(30L, "Compilers", 0);
        expectValidUser(12L);
        ReservationResponse r3 = reservationService.createReservation(30L, new UserPrincipal(12L, "student_3", "STUDENT"));
        mockServer.verify();
        mockServer.reset();

        // Student 2 tries to cancel Student 1's reservation -> 403 Forbidden
        mockMvc.perform(delete("/reservations/" + r1.getId()).header("Authorization", s2Jwt))
                .andExpect(status().isForbidden());

        // Student 1 cancels first WAITING reservation -> Student 2 becomes #1, Student 3 becomes #2
        mockMvc.perform(delete("/reservations/" + r1.getId()).header("Authorization", s1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        expectBookResponse(30L, "Compilers", 0);
        mockMvc.perform(get("/reservations/book/30/queue").header("Authorization", s2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.waitingCount").value(2))
                .andExpect(jsonPath("$.queue[0].username").value("student_2"))
                .andExpect(jsonPath("$.queue[0].queuePosition").value(1))
                .andExpect(jsonPath("$.queue[1].username").value("student_3"))
                .andExpect(jsonPath("$.queue[1].queuePosition").value(2));
        mockServer.verify();
        mockServer.reset();

        // Promote Student 2 via direct loan return, then Student 2 cancels READY_FOR_PICKUP -> auto-reassigns to Student 3!
        Loan activeLoan = new Loan();
        activeLoan.setUserId(99L);
        activeLoan.setBookId(30L);
        activeLoan.setIssueDate(LocalDate.now());
        activeLoan.setStatus("BORROWED");
        activeLoan = loanRepository.save(activeLoan);

        mockServer.expect(requestTo("http://FINE-SERVICE/fines/calculate"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("No fine", MediaType.TEXT_PLAIN));
        // NOTE: BookService /return must NOT be called because Student 2 claims the returned copy
        loanService.returnBook(activeLoan.getLoanId());
        mockServer.verify();
        mockServer.reset();

        BookReservation s2Ready = reservationRepository.findById(r2.getId()).orElseThrow();
        assertEquals(ReservationStatus.READY_FOR_PICKUP, s2Ready.getStatus());

        // Now Student 2 cancels READY_FOR_PICKUP -> copy shifts automatically to Student 3 (no stock increment!)
        mockMvc.perform(delete("/reservations/" + r2.getId()).header("Authorization", s2Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        BookReservation s3Promoted = reservationRepository.findById(r3.getId()).orElseThrow();
        assertEquals(ReservationStatus.READY_FOR_PICKUP, s3Promoted.getStatus());

        // Student 3 also cancels READY_FOR_PICKUP with nobody else waiting -> copy returns to BookService
        mockServer.expect(requestTo("http://BOOKSERVICE/books/30/return"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess());
        mockMvc.perform(delete("/reservations/" + r3.getId()).header("Authorization", s3Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 5, 6, 7 & 10: Return auto-assigns, duplicate checks, pickup & wrong user rejection")
    void testReturnAutoAssignAndPickupWorkflow() throws Exception {
        String s1Jwt = createToken(10L, "student_1", "STUDENT");
        String s2Jwt = createToken(11L, "student_2", "STUDENT");

        Loan borrowedLoan = new Loan();
        borrowedLoan.setUserId(99L);
        borrowedLoan.setBookId(50L);
        borrowedLoan.setIssueDate(LocalDate.now());
        borrowedLoan.setStatus("BORROWED");
        borrowedLoan = loanRepository.save(borrowedLoan);

        expectBookResponse(50L, "Microservices Architecture", 0);
        expectValidUser(10L);
        ReservationResponse s1Res = reservationService.createReservation(50L, new UserPrincipal(10L, "student_1", "STUDENT"));
        mockServer.verify();
        mockServer.reset();

        // TEST 10: Duplicate active reservation prevented
        expectBookResponse(50L, "Microservices Architecture", 0);
        expectValidUser(10L);
        mockMvc.perform(post("/reservations/50").header("Authorization", s1Jwt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already have an active reservation")));
        mockServer.verify();
        mockServer.reset();

        // TEST 5: Return borrowed book -> s1Res becomes READY_FOR_PICKUP with 48h window & single notification
        mockServer.expect(requestTo("http://FINE-SERVICE/fines/calculate"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("No fine", MediaType.TEXT_PLAIN));
        loanService.returnBook(borrowedLoan.getLoanId());
        mockServer.verify();
        mockServer.reset();

        BookReservation readyRes = reservationRepository.findById(s1Res.getId()).orElseThrow();
        assertEquals(ReservationStatus.READY_FOR_PICKUP, readyRes.getStatus());
        assertNotNull(readyRes.getAssignedDate());
        assertNotNull(readyRes.getExpiryDate());
        assertEquals(NotificationStatus.SENT, readyRes.getNotificationStatus());
        assertEquals(1, notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(10L).size());

        // Retrying return fails idempotently with 409 and sends no duplicate notification
        Long returnedLoanId = borrowedLoan.getLoanId();
        ResponseStatusException retryEx = assertThrows(ResponseStatusException.class, () -> loanService.returnBook(returnedLoanId));
        assertEquals(409, retryEx.getStatusCode().value());
        assertEquals(1, notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(10L).size());

        // TEST 7: Another student attempts pickup -> 403 Forbidden
        mockMvc.perform(post("/reservations/" + s1Res.getId() + "/pickup").header("Authorization", s2Jwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("only the user assigned")));

        // TEST 6: Assigned student collects book -> COMPLETED + Loan created
        expectBookResponse(50L, "Microservices Architecture", 0);
        mockMvc.perform(post("/reservations/" + s1Res.getId() + "/pickup").header("Authorization", s1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservation.status").value("COMPLETED"))
                .andExpect(jsonPath("$.loan.userId").value(10))
                .andExpect(jsonPath("$.loan.bookId").value(50))
                .andExpect(jsonPath("$.loan.status").value("BORROWED"));

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 8: Expired pickup window transitions to EXPIRED and reassigns to next waiting user")
    void testReservationExpiryAndAutoReassign() throws Exception {
        String s1Jwt = createToken(10L, "student_1", "STUDENT");

        BookReservation expiredRes = new BookReservation();
        expiredRes.setReservationNumber("RES-TEST-EXP1");
        expiredRes.setBookId(70L);
        expiredRes.setBookTitle("Kubernetes Patterns");
        expiredRes.setUserId(10L);
        expiredRes.setUsername("student_1");
        expiredRes.setReservationDate(LocalDateTime.now().minusDays(3));
        expiredRes.setAssignedDate(LocalDateTime.now().minusHours(50));
        expiredRes.setExpiryDate(LocalDateTime.now().minusHours(2));
        expiredRes.setPriority(ReservationPriority.STUDENT);
        expiredRes.setStatus(ReservationStatus.READY_FOR_PICKUP);
        expiredRes.setNotificationStatus(NotificationStatus.SENT);
        expiredRes = reservationRepository.save(expiredRes);

        BookReservation nextWaiting = new BookReservation();
        nextWaiting.setReservationNumber("RES-TEST-NEXT2");
        nextWaiting.setBookId(70L);
        nextWaiting.setBookTitle("Kubernetes Patterns");
        nextWaiting.setUserId(11L);
        nextWaiting.setUsername("student_2");
        nextWaiting.setReservationDate(LocalDateTime.now().minusDays(2));
        nextWaiting.setQueuePosition(1);
        nextWaiting.setPriority(ReservationPriority.STUDENT);
        nextWaiting.setStatus(ReservationStatus.WAITING);
        nextWaiting.setNotificationStatus(NotificationStatus.NONE);
        nextWaiting = reservationRepository.save(nextWaiting);

        // Attempt pickup after expiry -> 410 GONE + marks s1 EXPIRED + promotes s2 READY_FOR_PICKUP
        expectBookResponse(70L, "Kubernetes Patterns", 0);
        mockMvc.perform(post("/reservations/" + expiredRes.getId() + "/pickup").header("Authorization", s1Jwt))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value(containsString("expired")));

        BookReservation reloadedExpired = reservationRepository.findById(expiredRes.getId()).orElseThrow();
        BookReservation reloadedPromoted = reservationRepository.findById(nextWaiting.getId()).orElseThrow();

        assertEquals(ReservationStatus.EXPIRED, reloadedExpired.getStatus());
        assertEquals(ReservationStatus.READY_FOR_PICKUP, reloadedPromoted.getStatus());
        assertNotNull(reloadedPromoted.getExpiryDate());
        assertEquals(NotificationStatus.SENT, reloadedPromoted.getNotificationStatus());

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 9: Concurrent returns on same book serialize cleanly with zero duplicate assignment or lost copies")
    void testConcurrentBookReturns() throws Exception {
        Loan l1 = new Loan();
        l1.setUserId(1L);
        l1.setBookId(90L);
        l1.setIssueDate(LocalDate.now());
        l1.setStatus("BORROWED");
        l1 = loanRepository.save(l1);

        Loan l2 = new Loan();
        l2.setUserId(2L);
        l2.setBookId(90L);
        l2.setIssueDate(LocalDate.now());
        l2.setStatus("BORROWED");
        l2 = loanRepository.save(l2);

        BookReservation waiting = new BookReservation();
        waiting.setReservationNumber("RES-CONC-1");
        waiting.setBookId(90L);
        waiting.setBookTitle("Concurrency in Practice");
        waiting.setUserId(30L);
        waiting.setUsername("student_30");
        waiting.setReservationDate(LocalDateTime.now().minusHours(1));
        waiting.setQueuePosition(1);
        waiting.setPriority(ReservationPriority.STUDENT);
        waiting.setStatus(ReservationStatus.WAITING);
        waiting.setNotificationStatus(NotificationStatus.NONE);
        waiting = reservationRepository.save(waiting);

        // Expect 2 Fine calculations, and ONLY 1 BookService /return (the other copy goes to student_30)
        mockServer.expect(ExpectedCount.twice(), requestTo("http://FINE-SERVICE/fines/calculate"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("No fine", MediaType.TEXT_PLAIN));
        mockServer.expect(ExpectedCount.once(), requestTo("http://BOOKSERVICE/books/90/return"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Long loanId1 = l1.getLoanId();
        Long loanId2 = l2.getLoanId();

        List<Callable<Loan>> tasks = List.of(
                () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return loanService.returnBook(loanId1);
                },
                () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return loanService.returnBook(loanId2);
                }
        );

        List<Future<Loan>> futures = new ArrayList<>();
        for (Callable<Loan> task : tasks) {
            futures.add(pool.submit(task));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        for (Future<Loan> f : futures) {
            Loan returned = f.get(10, TimeUnit.SECONDS);
            assertEquals("RETURNED", returned.getStatus());
        }
        pool.shutdown();

        BookReservation assigned = reservationRepository.findById(waiting.getId()).orElseThrow();
        assertEquals(ReservationStatus.READY_FOR_PICKUP, assigned.getStatus());
        assertNotNull(assigned.getAssignedLoanId());
        assertEquals(1, notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(30L).size());

        mockServer.verify();
    }

    @Test
    @DisplayName("TEST 11: Security enforcement (JWT required, Admin endpoints restricted, Ownership checks, Bad IDs)")
    void testSecurityAndAuthorization() throws Exception {
        String studentJwt = createToken(10L, "student_1", "STUDENT");
        String otherStudentJwt = createToken(11L, "student_2", "STUDENT");
        String librarianJwt = createToken(5L, "librarian_admin", "LIBRARIAN");

        // Unauthenticated requests -> 401
        mockMvc.perform(get("/reservations/my"))
                .andExpect(status().isUnauthorized());

        // Student accessing admin endpoints -> 403 Forbidden
        mockMvc.perform(get("/reservations/admin/all").header("Authorization", studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reservations/admin/waiting").header("Authorization", studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/reservations/admin/process-expired").header("Authorization", studentJwt))
                .andExpect(status().isForbidden());

        // Librarian accessing admin endpoints -> 200 OK
        mockMvc.perform(get("/reservations/admin/all").header("Authorization", librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").exists());

        // Student cannot read another user's reservation details -> 403 Forbidden
        expectBookResponse(88L, "Clean Code", 0);
        expectValidUser(10L);
        ReservationResponse r1 = reservationService.createReservation(88L, new UserPrincipal(10L, "student_1", "STUDENT"));

        mockMvc.perform(get("/reservations/" + r1.getId()).header("Authorization", otherStudentJwt))
                .andExpect(status().isForbidden());

        // Owner & Librarian can inspect -> 200 OK
        mockMvc.perform(get("/reservations/" + r1.getId()).header("Authorization", studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(r1.getId()));
        mockMvc.perform(get("/reservations/" + r1.getId()).header("Authorization", librarianJwt))
                .andExpect(status().isOk());

        // Non-numeric ID -> 400 Bad Request; nonexistent ID -> 404 Not Found
        mockMvc.perform(get("/reservations/invalid-id").header("Authorization", studentJwt))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/reservations/999999").header("Authorization", studentJwt))
                .andExpect(status().isNotFound());

        mockServer.verify();
    }
}
