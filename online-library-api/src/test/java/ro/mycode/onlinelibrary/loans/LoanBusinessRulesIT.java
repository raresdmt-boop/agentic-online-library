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

/** F4 rules from FEATURES.md and api-contract.md that LoanIT does not cover. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class LoanBusinessRulesIT {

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
                .isbn(String.format("97800001%05d", isbnCounter))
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

    private MockHttpServletRequestBuilder borrowAs(String token, Book book) {
        return as(token, post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\": " + book.getId() + "}"));
    }

    @Test
    void borrowWithAMalformedOrWronglyTypedBodyGives400AndNoLoan() throws Exception {
        // Act + Assert
        mockMvc.perform(as(member, post("/api/loans").contentType(MediaType.APPLICATION_JSON).content("{")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(member, post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": \"abc\"}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as(member, post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": null}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("must not be null"));
        mockMvc.perform(as(member, post("/api/loans")))
                .andExpect(status().is4xxClientError());
        assertThat(loanRepository.count()).isZero();
    }

    @Test
    void returnedLoansDoNotCountTowardTheLimitOfThree() throws Exception {
        // Arrange
        String mine = memberId(member);
        saveLoan(mine, book("A", 2), TODAY.minusDays(10), TODAY.plusDays(4), null, "0.00");
        saveLoan(mine, book("B", 2), TODAY.minusDays(5), TODAY.plusDays(9), null, "0.00");
        saveLoan(mine, book("Done", 2), TODAY.minusDays(30), TODAY.minusDays(16), TODAY.minusDays(20), "0.00");
        Book third = book("C", 2);
        Book fourth = book("D", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(member, third)).andExpect(status().isCreated());
        mockMvc.perform(borrowAs(member, fourth))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You already have 3 loans not returned"));
        assertThat(loanRepository.count()).isEqualTo(4);
    }

    @Test
    void threeLoansNotReturnedWithOneDueTodayGiveTheLimitConflictNotTheOverdueOne() throws Exception {
        // Arrange
        String mine = memberId(member);
        saveLoan(mine, book("A", 2), TODAY.minusDays(14), TODAY, null, "0.00");
        saveLoan(mine, book("B", 2), TODAY.minusDays(5), TODAY.plusDays(9), null, "0.00");
        saveLoan(mine, book("C", 2), TODAY, TODAY.plusDays(14), null, "0.00");

        // Act + Assert
        mockMvc.perform(borrowAs(member, book("D", 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You already have 3 loans not returned"));
        assertThat(loanRepository.count()).isEqualTo(3);
    }

    @Test
    void anotherMembersOverdueLoanOrFullLimitDoesNotBlockThisMember() throws Exception {
        // Arrange
        String theirs = memberId(member2);
        saveLoan(theirs, book("Old", 2), TODAY.minusDays(20), TODAY.minusDays(6), null, "0.00");
        Book ion = book("Ion", 2);

        // Act + Assert
        mockMvc.perform(borrowAs(member, ion)).andExpect(status().isCreated());
        mockMvc.perform(borrowAs(member2, ion)).andExpect(status().isConflict());
        assertThat(loanRepository.count()).isEqualTo(2);
    }

    @Test
    void twoMembersCanBorrowTheSameBookWhileCopiesRemainAndAvailabilityFollows() throws Exception {
        // Arrange
        Book ion = book("Ion", 2);

        // Act
        mockMvc.perform(borrowAs(member, ion)).andExpect(status().isCreated());
        mockMvc.perform(get("/api/books/" + ion.getId())).andExpect(jsonPath("$.availableCopies").value(1));
        mockMvc.perform(borrowAs(member2, ion)).andExpect(status().isCreated());

        // Assert
        mockMvc.perform(get("/api/books/" + ion.getId())).andExpect(jsonPath("$.availableCopies").value(0));
        assertThat(loanRepository.countByBookIdAndReturnedAtIsNull(ion.getId())).isEqualTo(2);
    }

    @Test
    void returnOnTheDueDateHasNoFineAndOneDayLateCostsTwoLei() throws Exception {
        // Arrange
        Loan onTime = saveLoan(memberId(member), book("OnTime", 2), TODAY.minusDays(14), TODAY, null, "0.00");
        Loan oneDayLate = saveLoan(memberId(member), book("Late", 2), TODAY.minusDays(15), TODAY.minusDays(1), null,
                "0.00");

        // Act + Assert
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + onTime.getId() + "/return")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysLate").value(0))
                .andExpect(jsonPath("$.fine").value(0.00));
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + oneDayLate.getId() + "/return")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysLate").value(1))
                .andExpect(jsonPath("$.fine").value(2.00));
        assertThat(loanRepository.findById(oneDayLate.getId()).orElseThrow().getFine()).isEqualByComparingTo("2.00");
    }

    @Test
    void aSecondReturnKeepsTheFirstReturnDateAndFine() throws Exception {
        // Arrange
        Loan late = saveLoan(memberId(member), book("Late", 2), TODAY.minusDays(19), TODAY.minusDays(5), null, "0.00");
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + late.getId() + "/return"))).andExpect(status().isOk());

        // Act
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + late.getId() + "/return")))
                .andExpect(status().isConflict());

        // Assert
        Loan stored = loanRepository.findById(late.getId()).orElseThrow();
        assertThat(stored.getReturnedAt()).isEqualTo(TODAY);
        assertThat(stored.getFine()).isEqualByComparingTo("10.00");
    }

    @Test
    void renewingAfterAReturnIsRefusedEvenIfTheLoanWasNeverRenewed() throws Exception {
        // Arrange
        long id = saveLoan(memberId(member), book("Ion", 2), TODAY, TODAY.plusDays(14), null, "0.00").getId();
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + id + "/return"))).andExpect(status().isOk());

        // Act + Assert
        mockMvc.perform(as(member, patch("/api/loans/" + id + "/renew")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan " + id + " was already returned"));
        assertThat(loanRepository.findById(id).orElseThrow().isRenewed()).isFalse();
    }

    @Test
    void renewDoesNotChangeTheBorrowDateTheFineOrTheReturnDate() throws Exception {
        // Arrange
        Loan loan = saveLoan(memberId(member), book("Ion", 2), TODAY.minusDays(3), TODAY.plusDays(11), null, "0.00");

        // Act
        mockMvc.perform(as(member, patch("/api/loans/" + loan.getId() + "/renew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.borrowedAt").value("2026-01-12"))
                .andExpect(jsonPath("$.dueDate").value("2026-02-09"))
                .andExpect(jsonPath("$.returnedAt").doesNotExist())
                .andExpect(jsonPath("$.fine").value(0.00));

        // Assert
        Loan stored = loanRepository.findById(loan.getId()).orElseThrow();
        assertThat(stored.getBorrowedAt()).isEqualTo(TODAY.minusDays(3));
        assertThat(stored.getReturnedAt()).isNull();
    }

    @Test
    void adminSearchRejectsASizeOutsideOneToFiftyAndAcceptsTheBounds() throws Exception {
        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=0"))).andExpect(status().isBadRequest());
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=51"))).andExpect(status().isBadRequest());
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=1"))).andExpect(status().isOk());
        mockMvc.perform(as(librarian, get("/api/admin/loans?size=50")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    void adminSearchDefaultsToPageZeroWithTwelveItems() throws Exception {
        // Arrange
        Book ion = book("Ion", 20);
        String mine = memberId(member);
        for (int i = 0; i < 13; i++) {
            saveLoan(mine, ion, TODAY.minusDays(i), TODAY.plusDays(14 - i), null, "0.00");
        }

        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.content.length()").value(12))
                .andExpect(jsonPath("$.totalElements").value(13))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void adminSearchPaginatesInsideAStatusFilterAndShowsEveryMembersIdentity() throws Exception {
        // Arrange
        Book ion = book("Ion", 20);
        saveLoan(memberId(member), ion, TODAY.minusDays(3), TODAY.plusDays(11), null, "0.00");
        saveLoan(memberId(member2), ion, TODAY.minusDays(2), TODAY.plusDays(12), null, "0.00");
        saveLoan(memberId(member), ion, TODAY.minusDays(1), TODAY.plusDays(13), null, "0.00");
        saveLoan(memberId(member2), ion, TODAY.minusDays(30), TODAY.minusDays(16), TODAY.minusDays(11), "10.00");

        // Act + Assert
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=ACTIVE&size=2&page=1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));
        mockMvc.perform(as(librarian, get("/api/admin/loans?status=RETURNED")))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("RETURNED"));
    }

    @Test
    void aMembersLoanListStaysComputedAtTheClockDateAfterTheLibrarianRegistersTheReturn() throws Exception {
        // Arrange
        Loan late = saveLoan(memberId(member), book("Late", 2), TODAY.minusDays(19), TODAY.minusDays(5), null, "0.00");
        mockMvc.perform(as(member, get("/api/loans/" + late.getId())))
                .andExpect(jsonPath("$.status").value("OVERDUE"))
                .andExpect(jsonPath("$.daysLate").value(5))
                .andExpect(jsonPath("$.fine").value(10.00));

        // Act
        mockMvc.perform(as(librarian, patch("/api/admin/loans/" + late.getId() + "/return"))).andExpect(status().isOk());

        // Assert
        mockMvc.perform(as(member, get("/api/loans")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("RETURNED"))
                .andExpect(jsonPath("$[0].returnedAt").value("2026-01-15"))
                .andExpect(jsonPath("$[0].fine").value(10.00));
    }

    @Test
    void twoParallelReturnsOfTheSameLoanGiveOneOkAndOneConflictAndOneFine() throws Exception {
        // Arrange
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                Loan late = saveLoan(memberId(member), book("Late " + round, 2), TODAY.minusDays(19),
                        TODAY.minusDays(5), null, "0.00");
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (int attempt = 0; attempt < 2; attempt++) {
                    Callable<Integer> request = () -> {
                        ready.countDown();
                        go.await();
                        return mockMvc.perform(as(librarian, patch("/api/admin/loans/" + late.getId() + "/return")))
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
                Loan stored = loanRepository.findById(late.getId()).orElseThrow();
                assertThat(stored.getReturnedAt()).isEqualTo(TODAY);
                assertThat(stored.getFine()).isEqualByComparingTo("10.00");
                loanRepository.deleteAll();
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
