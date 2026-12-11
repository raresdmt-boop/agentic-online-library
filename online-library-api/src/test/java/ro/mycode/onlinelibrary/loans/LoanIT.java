package ro.mycode.onlinelibrary.loans;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.support.AuthSupport;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class LoanIT {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);

    private static String member;
    private static String member2;
    private static String librarian;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    private Author rebreanu;
    private int isbnCounter;

    @BeforeAll
    static void loginRealUsers() {
        AuthSupport auth = new AuthSupport();
        member = auth.memberToken();
        member2 = auth.member2Token();
        librarian = auth.librarianToken();
    }

    @BeforeEach
    void prepareDatabase() {
        cleanDatabase();
        rebreanu = authorRepository.save(AuthorFixtures.rebreanu(null));
    }

    @AfterEach
    void cleanDatabase() {
        loanRepository.deleteAll();
        bookRepository.deleteAll();
        authorRepository.deleteAll();
    }

    private Book book(String title, int totalCopies) {
        isbnCounter++;
        return bookRepository.save(Book.builder()
                .isbn(String.format("97800000%05d", isbnCounter))
                .title(title)
                .publishedYear(1920)
                .totalCopies(totalCopies)
                .createdAt(FixedClockConfiguration.NOW)
                .authors(new LinkedHashSet<>(List.of(rebreanu)))
                .build());
    }

    private String memberId(String token) throws Exception {
        MvcResult result = mockMvc.perform(as(token, get("/api/users/me"))).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString();
    }

    private Loan saveLoan(String memberId, Book book, LocalDate borrowedAt, LocalDate dueDate, LocalDate returnedAt,
            String fine) {
        return loanRepository.save(Loan.builder()
                .memberId(memberId).memberEmail("someone@library.test").memberName("Someone")
                .book(book).borrowedAt(borrowedAt).dueDate(dueDate).returnedAt(returnedAt)
                .fine(new BigDecimal(fine)).build());
    }

    private MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(token));
    }

    private MockHttpServletRequestBuilder borrowAs(String token, Object bookId) {
        MockHttpServletRequestBuilder request = post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\": " + bookId + "}");
        return token == null ? request : as(token, request);
    }

    private long borrow(String token, Book book) throws Exception {
        MvcResult result = mockMvc.perform(borrowAs(token, book.getId())).andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void borrowReturns201WithLocationFourteenDaysAndTheMemberFromTheToken() throws Exception {
        // Arrange
        Book ion = book("Ion", 3);

        // Act
        MvcResult result = mockMvc.perform(borrowAs(member, ion.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.borrowedAt").value("2026-01-15"))
                .andExpect(jsonPath("$.dueDate").value("2026-01-29"))
                .andExpect(jsonPath("$.returnedAt").doesNotExist())
                .andExpect(jsonPath("$.renewed").value(false))
                .andExpect(jsonPath("$.daysLate").value(0))
                .andExpect(jsonPath("$.fine").value(0.00))
                .andExpect(jsonPath("$.memberEmail").value(AuthSupport.MEMBER_EMAIL))
                .andExpect(jsonPath("$.memberName").isNotEmpty())
                .andExpect(jsonPath("$.bookId").value(ion.getId()))
                .andExpect(jsonPath("$.bookTitle").value("Ion"))
                .andReturn();

        // Assert
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/loans/" + id);
        Loan saved = loanRepository.findById(id).orElseThrow();
        assertThat(saved.getMemberId()).isEqualTo(memberId(member));
        assertThat(saved.getBorrowedAt()).isEqualTo(TODAY);
        assertThat(saved.getDueDate()).isEqualTo(TODAY.plusDays(14));
        mockMvc.perform(get("/api/books/" + ion.getId()))
                .andExpect(jsonPath("$.availableCopies").value(2));
    }

    @Test
    void borrowingTheSameBookTwiceGives409AndKeepsOneLoan() throws Exception {
        // Arrange
        Book ion = book("Ion", 3);
        borrow(member, ion);

        // Act + Assert
        mockMvc.perform(borrowAs(member, ion.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("You have already borrowed the book 'Ion' and have not returned it"));
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @Test
    void theFourthLoanOfTheSameMemberGives409AndKeepsThree() throws Exception {
        // Arrange
        borrow(member, book("A", 2));
        borrow(member, book("B", 2));
        borrow(member, book("C", 2));
        Book fourth = book("D", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(member, fourth.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You already have 3 loans not returned"));
        assertThat(loanRepository.count()).isEqualTo(3);
    }

    @Test
    void aMemberWithAnOverdueLoanCannotBorrowAnotherBook() throws Exception {
        // Arrange
        saveLoan(memberId(member), book("Old", 2), TODAY.minusDays(20), TODAY.minusDays(6), null, "0.00");
        Book ion = book("Ion", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(member, ion.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You have an overdue loan and cannot borrow another book"));
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @Test
    void aLoanDueTodayIsNotOverdueSoTheMemberCanStillBorrow() throws Exception {
        // Arrange
        saveLoan(memberId(member), book("Due today", 2), TODAY.minusDays(14), TODAY, null, "0.00");
        Book ion = book("Ion", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(member, ion.getId())).andExpect(status().isCreated());
        assertThat(loanRepository.count()).isEqualTo(2);
    }

    @Test
    void aBookWithoutFreeCopiesGives409ToTheOtherMember() throws Exception {
        // Arrange
        Book ion = book("Ion", 1);
        borrow(member, ion);

        // Act + Assert
        mockMvc.perform(borrowAs(member2, ion.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book 'Ion' has no copy available"));
        assertThat(loanRepository.count()).isEqualTo(1);
        mockMvc.perform(get("/api/books/" + ion.getId())).andExpect(jsonPath("$.availableCopies").value(0));
    }

    @Test
    void aReturnedLoanDoesNotBlockBorrowingTheSameBookAgain() throws Exception {
        // Arrange
        Book ion = book("Ion", 1);
        saveLoan(memberId(member), ion, TODAY.minusDays(10), TODAY.plusDays(4), TODAY.minusDays(2), "0.00");

        // Act + Assert
        mockMvc.perform(borrowAs(member, ion.getId())).andExpect(status().isCreated());
        assertThat(loanRepository.count()).isEqualTo(2);
    }

    @Test
    void borrowingAMissingBookGives404() throws Exception {
        // Act + Assert
        mockMvc.perform(borrowAs(member, 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Book with id 999999 was not found"));
        assertThat(loanRepository.count()).isZero();
    }

    @Test
    void borrowWithAnInvalidBodyGives400AndNoLoan() throws Exception {
        // Act + Assert
        mockMvc.perform(as(member, post("/api/loans").contentType(MediaType.APPLICATION_JSON).content("{}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("must not be null"));
        assertThat(loanRepository.count()).isZero();
    }

    @Test
    void onlyAMemberMayBorrow() throws Exception {
        // Arrange
        Book ion = book("Ion", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(null, ion.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(borrowAs(librarian, ion.getId())).andExpect(status().isForbidden());
        assertThat(loanRepository.count()).isZero();
    }

    @Test
    void twoParallelRequestsForTheLastCopyGiveOneCreatedAndOneConflict() throws Exception {
        // Arrange
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                loanRepository.deleteAll();
                Book lastCopy = book("Last copy " + round, 1);
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (String token : List.of(member, member2)) {
                    Callable<Integer> request = () -> {
                        ready.countDown();
                        go.await();
                        return mockMvc.perform(borrowAs(token, lastCopy.getId())).andReturn().getResponse().getStatus();
                    };
                    results.add(executor.submit(request));
                }

                // Act
                ready.await(10, TimeUnit.SECONDS);
                go.countDown();
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> result : results) {
                    statuses.add(result.get(30, TimeUnit.SECONDS));
                }

                // Assert
                assertThat(statuses).containsExactlyInAnyOrder(201, 409);
                assertThat(loanRepository.countByBookIdAndReturnedAtIsNull(lastCopy.getId())).isEqualTo(1);
                assertThat(loanRepository.count()).isEqualTo(1);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void listMineReturnsOnlyTheTokenMembersLoansNewestFirstWithComputedFields() throws Exception {
        // Arrange
        String mine = memberId(member);
        saveLoan(mine, book("Returned", 2), TODAY.minusDays(30), TODAY.minusDays(16), TODAY.minusDays(11), "10.00");
        saveLoan(mine, book("Overdue", 2), TODAY.minusDays(20), TODAY.minusDays(6), null, "0.00");
        saveLoan(mine, book("Active", 2), TODAY, TODAY.plusDays(14), null, "0.00");
        saveLoan(memberId(member2), book("Theirs", 2), TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(member, get("/api/loans")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].bookTitle").value("Active"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].bookTitle").value("Overdue"))
                .andExpect(jsonPath("$[1].status").value("OVERDUE"))
                .andExpect(jsonPath("$[1].daysLate").value(6))
                .andExpect(jsonPath("$[1].fine").value(12.00))
                .andExpect(jsonPath("$[2].bookTitle").value("Returned"))
                .andExpect(jsonPath("$[2].status").value("RETURNED"))
                .andExpect(jsonPath("$[2].returnedAt").value("2026-01-04"))
                .andExpect(jsonPath("$[2].daysLate").value(5))
                .andExpect(jsonPath("$[2].fine").value(10.00));
    }

    @Test
    void listMineReturns200WithAnEmptyArrayWhenTheMemberHasNoLoans() throws Exception {
        // Arrange
        saveLoan(memberId(member2), book("Theirs", 2), TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(member, get("/api/loans")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyAMemberMayListHisLoans() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/loans")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(librarian, get("/api/loans"))).andExpect(status().isForbidden());
    }

    @Test
    void getMineReturnsOwnLoanAndNotFoundForAnotherMembersLoanOrAMissingOne() throws Exception {
        // Arrange
        Loan mine = saveLoan(memberId(member), book("Mine", 2), TODAY, TODAY.plusDays(14), null, "0.00");
        Loan theirs = saveLoan(memberId(member2), book("Theirs", 2), TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(member, get("/api/loans/" + mine.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(mine.getId()))
                .andExpect(jsonPath("$.bookTitle").value("Mine"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(as(member, get("/api/loans/" + theirs.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Loan with id " + theirs.getId() + " was not found"));
        mockMvc.perform(as(member, get("/api/loans/999999")))
                .andExpect(status().isNotFound());
    }

    @Test
    void getMineWithANonNumericIdGives400() throws Exception {
        // Act + Assert
        mockMvc.perform(as(member, get("/api/loans/abc"))).andExpect(status().isBadRequest());
    }

    @Test
    void onlyAMemberMayReadALoanById() throws Exception {
        // Arrange
        Loan mine = saveLoan(memberId(member), book("Mine", 2), TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(get("/api/loans/" + mine.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(as(librarian, get("/api/loans/" + mine.getId()))).andExpect(status().isForbidden());
    }

    @Test
    void renewMovesTheDueDateByFourteenDaysOnceAndTheSecondTimeGives409() throws Exception {
        // Arrange
        long id = borrow(member, book("Ion", 2));

        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/" + id + "/renew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value("2026-02-12"))
                .andExpect(jsonPath("$.renewed").value(true))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(as(member, patch("/api/loans/" + id + "/renew")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan " + id + " was already renewed once"));
        assertThat(loanRepository.findById(id).orElseThrow().getDueDate()).isEqualTo(TODAY.plusDays(28));
    }

    @Test
    void renewOnAnotherMembersOrAMissingLoanGives404AndChangesNothing() throws Exception {
        // Arrange
        long id = borrow(member, book("Ion", 2));

        // Act + Assert
        mockMvc.perform(as(member2, patch("/api/loans/" + id + "/renew")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(member, patch("/api/loans/999999/renew")))
                .andExpect(status().isNotFound());
        Loan unchanged = loanRepository.findById(id).orElseThrow();
        assertThat(unchanged.isRenewed()).isFalse();
        assertThat(unchanged.getDueDate()).isEqualTo(TODAY.plusDays(14));
    }

    @Test
    void renewOnAnOverdueLoanGives409AndChangesNothing() throws Exception {
        // Arrange
        Loan overdue = saveLoan(memberId(member), book("Old", 2), TODAY.minusDays(20), TODAY.minusDays(6), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/" + overdue.getId() + "/renew")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan " + overdue.getId() + " is overdue and cannot be renewed"));
        Loan unchanged = loanRepository.findById(overdue.getId()).orElseThrow();
        assertThat(unchanged.isRenewed()).isFalse();
        assertThat(unchanged.getDueDate()).isEqualTo(TODAY.minusDays(6));
    }

    @Test
    void renewOnAReturnedLoanGives409AndChangesNothing() throws Exception {
        // Arrange
        Loan returned = saveLoan(memberId(member), book("Done", 2), TODAY.minusDays(10), TODAY.plusDays(4),
                TODAY.minusDays(2), "0.00");

        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/" + returned.getId() + "/renew")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan " + returned.getId() + " was already returned"));
        assertThat(loanRepository.findById(returned.getId()).orElseThrow().isRenewed()).isFalse();
    }

    @Test
    void renewOnTheDueDateItselfIsAllowed() throws Exception {
        // Arrange
        Loan dueToday = saveLoan(memberId(member), book("Today", 2), TODAY.minusDays(14), TODAY, null, "0.00");

        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/" + dueToday.getId() + "/renew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value("2026-01-29"));
    }

    @Test
    void renewWithANonNumericIdGives400() throws Exception {
        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/abc/renew"))).andExpect(status().isBadRequest());
    }

    @Test
    void onlyAMemberMayRenew() throws Exception {
        // Arrange
        long id = borrow(member, book("Ion", 2));

        // Act + Assert
        mockMvc.perform(patch("/api/loans/" + id + "/renew")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(librarian, patch("/api/loans/" + id + "/renew"))).andExpect(status().isForbidden());
        assertThat(loanRepository.findById(id).orElseThrow().isRenewed()).isFalse();
    }

    @Test
    void twoParallelRenewalsOfTheSameLoanGiveOneOkAndOneConflict() throws Exception {
        // Arrange
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                long id = borrow(member, book("Renew " + round, 2));
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (int attempt = 0; attempt < 2; attempt++) {
                    Callable<Integer> request = () -> {
                        ready.countDown();
                        go.await();
                        return mockMvc.perform(as(member, patch("/api/loans/" + id + "/renew")))
                                .andReturn().getResponse().getStatus();
                    };
                    results.add(executor.submit(request));
                }

                // Act
                ready.await(10, TimeUnit.SECONDS);
                go.countDown();
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> result : results) {
                    statuses.add(result.get(30, TimeUnit.SECONDS));
                }

                // Assert
                assertThat(statuses).containsExactlyInAnyOrder(200, 409);
                assertThat(loanRepository.findById(id).orElseThrow().getDueDate()).isEqualTo(TODAY.plusDays(28));
                loanRepository.deleteAll();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void adminSearchFiltersByStatusAtTheClockDateAndCountsTheDueDateAsActive() throws Exception {
        // Arrange
        Book ion = book("Ion", 5);
        saveLoan(memberId(member), ion, TODAY.minusDays(14), TODAY, null, "0.00");
        saveLoan(memberId(member2), ion, TODAY.minusDays(20), TODAY.minusDays(1), null, "0.00");
        saveLoan(memberId(member), ion, TODAY.minusDays(30), TODAY.minusDays(16), TODAY.minusDays(11), "10.00");
        saveLoan(memberId(member2), ion, TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].borrowedAt").value("2026-01-15"));
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=ACTIVE")))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.content[1].status").value("ACTIVE"));
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=OVERDUE")))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("OVERDUE"))
                .andExpect(jsonPath("$.content[0].daysLate").value(1))
                .andExpect(jsonPath("$.content[0].fine").value(2.00));
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=RETURNED")))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("RETURNED"))
                .andExpect(jsonPath("$.content[0].fine").value(10.00))
                .andExpect(jsonPath("$.content[0].bookTitle").value("Ion"));
    }

    @Test
    void adminSearchPaginatesNewestFirstAndReturnsAnEmptyPageBeyondTheLast() throws Exception {
        // Arrange
        Book ion = book("Ion", 5);
        saveLoan(memberId(member), ion, TODAY.minusDays(3), TODAY.plusDays(11), null, "0.00");
        saveLoan(memberId(member2), ion, TODAY.minusDays(2), TODAY.plusDays(12), null, "0.00");
        saveLoan(memberId(member), ion, TODAY.minusDays(1), TODAY.plusDays(13), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=2&page=1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].borrowedAt").value("2026-01-12"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=50&page=" + Integer.MAX_VALUE / 50)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void adminSearchReturns400ForAnInvalidStatusOrPage() throws Exception {
        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=abc")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
        mockMvc.perform(as(librarian, get("/api/admin/loans?page=-1")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyALibrarianMayListAllLoans() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/admin/loans")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(member, get("/api/admin/loans"))).andExpect(status().isForbidden());
    }

    @Test
    void returnOnTimeClosesTheLoanWithNoFineAndASecondReturnGives409() throws Exception {
        // Arrange
        long id = borrow(member, book("Ion", 2));

        // Act + Assert
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + id + "/return")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.returnedAt").value("2026-01-15"))
                .andExpect(jsonPath("$.daysLate").value(0))
                .andExpect(jsonPath("$.fine").value(0.00));
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + id + "/return")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan " + id + " was already returned"));
        Loan stored = loanRepository.findById(id).orElseThrow();
        assertThat(stored.getReturnedAt()).isEqualTo(TODAY);
        assertThat(stored.getFine()).isEqualByComparingTo("0.00");
    }

    @Test
    void returnFiveDaysAfterTheDueDateGivesFiveLateDaysAndATenLeiFine() throws Exception {
        // Arrange
        Loan late = saveLoan(memberId(member), book("Late", 2), TODAY.minusDays(19), TODAY.minusDays(5), null, "0.00");

        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=OVERDUE")))
                .andExpect(jsonPath("$.content[0].fine").value(10.00));
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + late.getId() + "/return")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.daysLate").value(5))
                .andExpect(jsonPath("$.fine").value(10.00));
        assertThat(loanRepository.findById(late.getId()).orElseThrow().getFine()).isEqualByComparingTo("10.00");
        mockMvc.perform(as(member, get("/api/loans/" + late.getId())))
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.fine").value(10.00));
    }

    @Test
    void returnOfAMissingLoanGives404() throws Exception {
        // Act + Assert
        mockMvc.perform(as(librarian, patch("/api/admin/loans/999999/return")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Loan with id 999999 was not found"));
    }

    @Test
    void returnWithANonNumericIdGives400() throws Exception {
        // Act + Assert
        mockMvc.perform(as(librarian, patch("/api/admin/loans/abc/return"))).andExpect(status().isBadRequest());
    }

    @Test
    void onlyALibrarianMayRegisterAReturn() throws Exception {
        // Arrange
        long id = borrow(member, book("Ion", 2));

        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/" + id + "/return")).andExpect(status().isUnauthorized());
        mockMvc.perform(as(member, patch("/api/admin/loans/" + id + "/return"))).andExpect(status().isForbidden());
        assertThat(loanRepository.findById(id).orElseThrow().getReturnedAt()).isNull();
    }

    @Test
    void returnFreesTheCopyForTheOtherMemberAndTheMemberCanBorrowAgain() throws Exception {
        // Arrange
        Book lastCopy = book("Last copy", 1);
        long first = borrow(member, lastCopy);
        mockMvc.perform(borrowAs(member2, lastCopy.getId())).andExpect(status().isConflict());

        // Act
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + first + "/return"))).andExpect(status().isOk());

        // Assert
        mockMvc.perform(get("/api/books/" + lastCopy.getId())).andExpect(jsonPath("$.availableCopies").value(1));
        mockMvc.perform(borrowAs(member2, lastCopy.getId())).andExpect(status().isCreated());
        mockMvc.perform(get("/api/books/" + lastCopy.getId())).andExpect(jsonPath("$.availableCopies").value(0));
    }

    @Test
    void returningTheOverdueLoanLetsTheMemberBorrowAgain() throws Exception {
        // Arrange
        Loan overdue = saveLoan(memberId(member), book("Old", 2), TODAY.minusDays(20), TODAY.minusDays(6), null, "0.00");
        Book ion = book("Ion", 2);
        mockMvc.perform(borrowAs(member, ion.getId())).andExpect(status().isConflict());

        // Act
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + overdue.getId() + "/return")))
                .andExpect(status().isOk());

        // Assert
        mockMvc.perform(borrowAs(member, ion.getId())).andExpect(status().isCreated());
    }
}
