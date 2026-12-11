package ro.mycode.onlinelibrary.loans;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
class LoanMemberLimitConcurrencyIT {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 15);
    private static final int ROUNDS = 10;

    private static String member;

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
    static void loginRealUser() {
        member = new AuthSupport().memberToken();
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

    private String memberId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(member))).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString();
    }

    private void saveLoan(String memberId, Book book) {
        loanRepository.save(Loan.builder()
                .memberId(memberId).memberEmail("someone@library.test").memberName("Someone")
                .book(book).borrowedAt(TODAY.minusDays(2)).dueDate(TODAY.plusDays(12)).returnedAt(null)
                .fine(new BigDecimal("0.00")).build());
    }

    @Test
    void twoParallelBorrowsOfTheSameMemberWithTwoLoansGiveOneCreatedAndOneConflictAndExactlyThreeLoans()
            throws Exception {
        // Arrange
        String memberId = memberId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                loanRepository.deleteAll();
                bookRepository.deleteAll();
                saveLoan(memberId, book("Held A " + round, 2));
                saveLoan(memberId, book("Held B " + round, 2));
                List<Book> wanted = List.of(book("Wanted X " + round, 2), book("Wanted Y " + round, 2));
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (Book target : wanted) {
                    Callable<Integer> request = () -> {
                        ready.countDown();
                        go.await();
                        return mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"bookId\": " + target.getId() + "}")
                                        .header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(member)))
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
                assertThat(statuses).as("round %d", round).containsExactlyInAnyOrder(201, 409);
                assertThat(loanRepository.findByMemberIdAndReturnedAtIsNull(memberId))
                        .as("round %d", round).hasSize(3);
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
