package org.torpedoquery.jpa.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.torpedoquery.jpa.Torpedo.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.DateTimeField;
import org.torpedoquery.jpa.DeleteQuery;
import org.torpedoquery.jpa.MapJoin;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.UpdateQuery;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.it.model.AddressRecord;
import org.torpedoquery.jpa.it.model.Author;
import org.torpedoquery.jpa.it.model.BankTransferPayment;
import org.torpedoquery.jpa.it.model.Book;
import org.torpedoquery.jpa.it.model.BookStatus;
import org.torpedoquery.jpa.it.model.BookSummary;
import org.torpedoquery.jpa.it.model.CreditCardPayment;
import org.torpedoquery.jpa.it.model.Payment;
import org.torpedoquery.jpa.it.model.Publisher;

import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.NonUniqueResultException;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.Tuple;

/**
 * Full end-to-end integration test suite running against real
 * Hibernate ORM 7.4.18.Final + H2 2.6.260 with strict JPA 3.2 compliance
 * ({@code hibernate.jpa.compliance.query=true}).
 */
class Hibernate7JpaComplianceIntegrationTest {

    private static EntityManagerFactory emf;
    private EntityManager em;

    @BeforeAll
    static void initEmf() {
        PersistenceConfiguration config = new PersistenceConfiguration("torpedo-jpa32-it")
                .managedClass(Publisher.class)
                .managedClass(Author.class)
                .managedClass(Book.class)
                .managedClass(Payment.class)
                .managedClass(CreditCardPayment.class)
                .managedClass(BankTransferPayment.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:torpedo_core_it;DB_CLOSE_DELAY=-1")
                .property(PersistenceConfiguration.JDBC_USER, "sa")
                .property(PersistenceConfiguration.JDBC_PASSWORD, "")
                .property("hibernate.hbm2ddl.auto", "create-drop")
                .property("hibernate.jpa.compliance.query", "true")
                .property("hibernate.show_sql", "false");
        emf = Persistence.createEntityManagerFactory(config);

        EntityManager seed = emf.createEntityManager();
        seed.getTransaction().begin();

        Publisher oReilly = new Publisher("O'Reilly", "USA");
        Publisher manning = new Publisher("Manning", "USA");
        seed.persist(oReilly);
        seed.persist(manning);

        Author alice = new Author("Alice Martin", "alice@example.com",
                new AddressRecord("Montreal", "Canada", "H2X 1Y4"));
        Author bob = new Author("Bob Chen", "bob@example.com",
                new AddressRecord("Toronto", "Canada", "M5V 2T6"));
        Author clara = new Author("Clara Diaz", "clara@example.com",
                new AddressRecord("Paris", "France", "75001"));

        Book b1 = new Book("Java Persistence 101", 400, new BigDecimal("49.99"),
                LocalDate.of(2024, 3, 15), BookStatus.PUBLISHED, manning);
        b1.getTags().addAll(List.of("java", "jpa", "hibernate"));
        b1.getMetadata().put("edition", "3rd");
        b1.getMetadata().put("language", "en");
        b1.setCoverData("cover1".getBytes(StandardCharsets.UTF_8));
        alice.addBook(b1);

        Book b2 = new Book("Modern SQL Mastery", 520, new BigDecimal("59.50"),
                LocalDate.of(2023, 8, 1), BookStatus.PUBLISHED, oReilly);
        b2.getTags().addAll(List.of("sql", "database"));
        b2.getMetadata().put("edition", "1st");
        alice.addBook(b2);

        Book b3 = new Book("50%_Discount Guide", 180, new BigDecimal("19.99"),
                LocalDate.of(2025, 1, 10), BookStatus.DRAFT, oReilly);
        b3.getTags().add("promo");
        bob.addBook(b3);

        Book b4 = new Book("Cloud Native Java", 350, new BigDecimal("45.00"),
                null, BookStatus.PUBLISHED, manning);
        b4.getTags().add("java");
        bob.addBook(b4);

        seed.persist(alice);
        seed.persist(bob);
        seed.persist(clara); // Author with zero books for EXISTS / NOT EXISTS / isEmpty tests

        seed.persist(new CreditCardPayment(new BigDecimal("120.00"), "4242"));
        seed.persist(new CreditCardPayment(new BigDecimal("80.00"), "1111"));
        seed.persist(new BankTransferPayment(new BigDecimal("250.00"), "FR76123456"));

        seed.getTransaction().commit();
        seed.close();
    }

    @AfterAll
    static void closeEmf() {
        if (emf != null) {
            emf.close();
        }
    }

    @BeforeEach
    void openEm() {
        em = emf.createEntityManager();
    }

    @AfterEach
    void closeEm() {
        TorpedoMagic.clear();
        if (em != null && em.isOpen()) {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    @Test
    void basicSelectGetStreamAndThreadLocalCleanup() {
        Book b = from(Book.class);
        where(b.getTitle()).eq("Java Persistence 101");
        Optional<Book> found = select(b).get(em);
        assertTrue(found.isPresent());
        assertEquals(400, found.get().getPages());
        assertEquals(null, TorpedoMagic.getQuery());

        Book bNone = from(Book.class);
        where(bNone.getTitle()).eq("Does Not Exist");
        assertTrue(select(bNone).get(em).isEmpty());

        Book bMany = from(Book.class);
        assertThrows(NonUniqueResultException.class, () -> select(bMany).get(em));

        Book bStream = from(Book.class);
        orderBy(asc(bStream.getTitle()));
        try (var stream = select(bStream).stream(em)) {
            assertEquals(4L, stream.count());
        }
    }

    @Test
    void selectNewJavaRecordAndTuple() {
        Book b = from(Book.class);
        Author a = innerJoin(b.getAuthor());
        where(b.getStatus()).eq(BookStatus.PUBLISHED);
        orderBy(asc(b.getTitle()));

        List<BookSummary> summaries = selectNew(BookSummary.class, b.getId(), b.getTitle(), a.getName()).list(em);
        assertEquals(3, summaries.size());
        assertEquals("Cloud Native Java", summaries.get(0).title());
        assertEquals("Bob Chen", summaries.get(0).authorName());

        Book b2 = from(Book.class);
        orderBy(asc(b2.getTitle()));
        List<Tuple> tuples = select(b2.getTitle(), b2.getPages()).tupleList(em);
        assertEquals(4, tuples.size());
        assertEquals("50%_Discount Guide", tuples.get(0).get(0));
        assertEquals(180, tuples.get(0).get(1));
    }

    @Test
    void joinFetchAndEntityGraphPreventLazyLoading() {
        Book b = from(Book.class);
        leftJoinFetch(b.getAuthor());
        where(b.getTitle()).eq("Java Persistence 101");
        Book loaded = select(b).get(em).orElseThrow();
        em.detach(loaded);
        assertTrue(emf.getPersistenceUnitUtil().isLoaded(loaded, "author"));
        assertEquals("Alice Martin", loaded.getAuthor().getName());

        em.clear();
        EntityGraph<Book> graph = em.createEntityGraph(Book.class);
        graph.addAttributeNodes("publisher");
        Book bg = from(Book.class);
        where(bg.getTitle()).eq("Modern SQL Mastery");
        Book withGraph = select(bg).setFetchGraph(graph).get(em).orElseThrow();
        assertTrue(emf.getPersistenceUnitUtil().isLoaded(withGraph, "publisher"));
        assertEquals("O'Reilly", withGraph.getPublisher().getName());
    }

    @Test
    void groupByHavingOrderByAndNullsLast() {
        Book b = from(Book.class);
        Author a = innerJoin(b.getAuthor());
        groupBy(a.getName()).having(count(b)).gte(1L);
        orderBy(desc(count(b)), asc(a.getName()));

        List<Object[]> rows = select(a.getName(), count(b), sum(b.getPages()), avg(b.getPages())).list(em);
        assertEquals(2, rows.size());
        assertEquals(2L, rows.get(0)[1]);
        assertInstanceOfDouble(rows.get(0)[3]);

        Book bDates = from(Book.class);
        orderBy(asc(bDates.getPublishedDate()).nullsLast());
        List<Book> sorted = select(bDates).list(em);
        assertEquals(4, sorted.size());
        assertEquals("Cloud Native Java", sorted.get(3).getTitle());

        Book bDatesFirst = from(Book.class);
        orderBy(asc(bDatesFirst.getPublishedDate()).nullsFirst());
        List<Book> sortedFirst = select(bDatesFirst).list(em);
        assertEquals("Cloud Native Java", sortedFirst.get(0).getTitle());
    }

    private static void assertInstanceOfDouble(Object value) {
        assertTrue(value instanceof Double, "Expected Double from avg(), got: " + value.getClass());
    }

    @Test
    void polymorphicTypeAndTreat() {
        Payment p = from(Payment.class);
        where(p).eq(CreditCardPayment.class);
        List<Payment> cardPayments = select(p).list(em);
        assertEquals(2, cardPayments.size());

        Payment p2 = from(Payment.class);
        CreditCardPayment cc = treat(p2, CreditCardPayment.class);
        where(cc.getLastFour()).eq("4242");
        Payment found = select(p2).get(em).orElseThrow();
        assertTrue(found instanceof CreditCardPayment);
        assertEquals("4242", ((CreditCardPayment) found).getLastFour());
    }

    @Test
    void collectionSizeIsEmptyMemberOfAndMapFunctions() {
        Author a = from(Author.class);
        where(a.getBooks()).size().gte(2);
        List<Author> prolific = select(a).list(em);
        assertEquals(2, prolific.size());

        Author aEmpty = from(Author.class);
        where(aEmpty.getBooks()).isEmpty();
        List<Author> noBooks = select(aEmpty).list(em);
        assertEquals(1, noBooks.size());
        assertEquals("Clara Diaz", noBooks.get(0).getName());

        Book b = from(Book.class);
        where(b.getTags()).memberOf("jpa");
        assertEquals(1, select(b).list(em).size());

        Book bm = from(Book.class);
        MapJoin<String, String> metaJoin = joinMap(bm.getMetadata());
        where(metaJoin.key()).eq("edition");
        List<Object[]> entries = select(bm.getTitle(), metaJoin.value()).list(em);
        assertEquals(2, entries.size());
    }

    @Test
    void subqueriesExistsNotExistsAndReusedSubquery() {
        Author outer = from(Author.class);
        Book sub = from(Book.class);
        where(sub.getAuthor()).eq(outer);
        Query<Long> subQuery = select(sub.getId());
        // Inspect subquery before embedding
        assertNotNull(subQuery.getQuery());

        exists(outer, subQuery);
        assertEquals(2, select(outer).list(em).size());

        Author outer2 = from(Author.class);
        Book sub2 = from(Book.class);
        where(sub2.getAuthor()).eq(outer2);
        notExists(outer2, select(sub2.getId()));
        List<Author> withoutBooks = select(outer2).list(em);
        assertEquals(1, withoutBooks.size());
        assertEquals("Clara Diaz", withoutBooks.get(0).getName());

        // IN subquery with parameters
        Book bSub = from(Book.class);
        where(bSub.getStatus()).eq(BookStatus.DRAFT);
        Book bMain = from(Book.class);
        where(bMain.getId()).in(select(bSub.getId()));
        assertEquals(1, select(bMain).list(em).size());
    }

    @Test
    void caseWhenCoalesceNullifCastIdVersion() {
        Book b = from(Book.class);
        OnGoingLogicalCondition isLong = condition(b.getPages()).gte(400);
        ComparableFunction<String> tier = Torpedo.<String>caseWhen(isLong)
                .then("LONG")
                .when(condition(b.getPages()).gte(300)).then("MEDIUM")
                .otherwise("SHORT");
        orderBy(asc(b.getTitle()));

        List<Object[]> rows = select(
                id(b, Long.class),
                version(b, Long.class),
                b.getTitle(),
                tier,
                cast(b.getPages(), String.class),
                nullif(b.getStatus(), BookStatus.DRAFT)
        ).list(em);

        assertEquals(4, rows.size());
        assertEquals("SHORT", rows.get(0)[3]); // 180 pages (50%_Discount Guide)
        assertEquals("180", rows.get(0)[4]);
        assertEquals(null, rows.get(0)[5]); // DRAFT -> nullif -> null
        assertEquals("MEDIUM", rows.get(1)[3]); // 350 pages (Cloud Native Java)
        assertEquals("LONG", rows.get(2)[3]); // 400 pages (Java Persistence 101)
    }

    @Test
    void stringMathDateTimeFunctionsAndEscapedLike() {
        Book b = from(Book.class);
        where(b.getTitle()).like().anyEscaped("50%_");
        assertEquals(1, select(b).list(em).size());

        Book bIlike = from(Book.class);
        where(bIlike.getTitle()).ilike().any("PERSISTENCE")
                .and(bIlike.getTitle()).eqIgnoreCase("java persistence 101");
        assertEquals(1, select(bIlike).list(em).size());

        Book bf = from(Book.class);
        where(bf.getTitle()).eq("Java Persistence 101");
        Object[] row = select(
                concat(bf.getTitle(), "!", "!"),
                left(bf.getTitle(), 4),
                right(bf.getTitle(), 3),
                replace(bf.getTitle(), "101", "3.2"),
                substring(bf.getTitle(), 1, 4),
                locate("Persistence", bf.getTitle()),
                extract(DateTimeField.YEAR, bf.getPublishedDate()),
                abs(bf.getPages()),
                mod(bf.getPages(), 300),
                ceiling(bf.getPrice()),
                floor(bf.getPrice()),
                sqrt(bf.getPages())
        ).get(em).orElseThrow();

        assertEquals("Java Persistence 101!!", row[0]);
        assertEquals("Java", row[1]);
        assertEquals("101", row[2]);
        assertEquals("Java Persistence 3.2", row[3]);
        assertEquals("Java", row[4]);
        assertEquals(6, row[5]);
        assertEquals(2024, row[6]);
        assertEquals(400, row[7]);
        assertEquals(100, row[8]);
        assertEquals(0, new BigDecimal("50").compareTo((BigDecimal) row[9]));
        assertEquals(0, new BigDecimal("49").compareTo((BigDecimal) row[10]));
        assertEquals(20.0, (Double) row[11], 0.001);

        Book bLocal = from(Book.class);
        where(bLocal.getPublishedDate()).lt(localDate());
        assertEquals(3, select(bLocal).list(em).size());
    }

    @Test
    void countExistsPaginationAndSetOperations() {
        Book b = from(Book.class);
        where(b.getStatus()).eq(BookStatus.PUBLISHED);
        orderBy(asc(b.getTitle()));
        Query<Book> query = select(b);

        assertEquals(3L, query.count(em));
        assertTrue(query.exists(em));

        Book bEmpty = from(Book.class);
        where(bEmpty.getTitle()).in(List.of());
        assertFalse(select(bEmpty).exists(em));

        // Pagination
        Book bp = from(Book.class);
        orderBy(asc(bp.getTitle()));
        List<Book> page = select(bp).setFirstResult(1).setMaxResults(2).list(em);
        assertEquals(2, page.size());

        // Set operations (UNION / INTERSECT / EXCEPT)
        Book u1 = from(Book.class);
        where(u1.getPages()).lt(200);
        Book u2 = from(Book.class);
        where(u2.getPages()).gt(500);
        List<String> unionTitles = select(u1.getTitle()).union(select(u2.getTitle())).list(em);
        assertEquals(2, unionTitles.size());

        Book e1 = from(Book.class);
        Book e2 = from(Book.class);
        where(e2.getStatus()).eq(BookStatus.DRAFT);
        List<String> exceptTitles = select(e1.getTitle()).except(select(e2.getTitle())).list(em);
        assertEquals(3, exceptTitles.size());
    }

    @Test
    void embeddableRecordPathNavigationWorksInHibernate7() {
        Author a = from(Author.class);
        where(stringPath(a, Author::getAddress, AddressRecord::city)).eq("Montreal");
        Author found = select(a).get(em).orElseThrow();
        assertEquals("Alice Martin", found.getName());
        assertEquals("Canada", found.getAddress().country());
    }

    @Test
    void bulkUpdateAndDeleteWorkEndToEnd() {
        em.getTransaction().begin();

        Book temp = new Book("Temp Book", 100, new BigDecimal("10.00"),
                LocalDate.of(2020, 1, 1), BookStatus.ARCHIVED, null);
        em.persist(temp);
        em.flush();

        Book bu = from(Book.class);
        where(bu.getTitle()).eq("Temp Book");
        UpdateQuery<Book> uq = update(bu).set(bu.getTitle(), "Temp Book Updated");
        int updated = uq.execute(em);
        assertEquals(1, updated);

        Book bd = from(Book.class);
        where(bd.getTitle()).eq("Temp Book Updated");
        DeleteQuery<Book> dq = delete(bd);
        int deleted = dq.execute(em);
        assertEquals(1, deleted);

        em.getTransaction().rollback();
    }

    @Test
    void concurrentThreadsAreIsolated() throws Exception {
        var executor = Executors.newFixedThreadPool(16);
        try {
            List<Future<String>> futures = IntStream.range(0, 64)
                    .mapToObj(i -> executor.submit(() -> {
                        String expected = (i % 2 == 0) ? "Java Persistence 101" : "Modern SQL Mastery";
                        Query<String> q = Torpedo.query(Book.class, (s, b) -> {
                            s.where(b.getTitle()).eq(expected);
                            return s.select(b.getTitle());
                        });
                        try (EntityManager threadEm = emf.createEntityManager()) {
                            return q.get(threadEm).orElseThrow();
                        }
                    }))
                    .toList();

            for (int i = 0; i < futures.size(); i++) {
                String expected = (i % 2 == 0) ? "Java Persistence 101" : "Modern SQL Mastery";
                assertEquals(expected, futures.get(i).get());
            }
        } finally {
            executor.shutdown();
        }
    }
}
