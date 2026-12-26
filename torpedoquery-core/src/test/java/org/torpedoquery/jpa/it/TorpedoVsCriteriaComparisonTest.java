package org.torpedoquery.jpa.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.torpedoquery.jpa.TorpedoFunction.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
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

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Verifies 8 realistic dynamic JPA query tasks produce identical results in
 * TorpedoQuery 3 ({@code Torpedo.query}) and standard JPA Criteria API on
 * Hibernate ORM 7.4 with strict JPA 3.2 compliance.
 */
class TorpedoVsCriteriaComparisonTest {

    private static EntityManagerFactory emf;
    private EntityManager em;

    @BeforeAll
    static void initEmf() {
        PersistenceConfiguration config = new PersistenceConfiguration("torpedo-vs-criteria-it")
                .managedClass(Publisher.class)
                .managedClass(Author.class)
                .managedClass(Book.class)
                .managedClass(Payment.class)
                .managedClass(CreditCardPayment.class)
                .managedClass(BankTransferPayment.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:torpedo_vs_criteria_it;DB_CLOSE_DELAY=-1")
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
        Book b2 = new Book("Hibernate Deep Dive", 650, new BigDecimal("59.99"),
                LocalDate.of(2025, 1, 10), BookStatus.PUBLISHED, oReilly);
        Book b3 = new Book("Draft Notes on JPA", 120, new BigDecimal("19.99"),
                LocalDate.of(2026, 2, 1), BookStatus.DRAFT, oReilly);
        Book b4 = new Book("Spring Data Mastery", 500, new BigDecimal("44.99"),
                LocalDate.of(2025, 6, 20), BookStatus.PUBLISHED, manning);

        alice.addBook(b1);
        alice.addBook(b2);
        bob.addBook(b3);
        bob.addBook(b4);

        seed.persist(alice);
        seed.persist(bob);
        seed.persist(clara);

        seed.persist(new CreditCardPayment(new BigDecimal("100.00"), "4242"));
        seed.persist(new CreditCardPayment(new BigDecimal("250.00"), "1111"));
        seed.persist(new BankTransferPayment(new BigDecimal("500.00"), "CA001"));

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
    void setUp() {
        em = emf.createEntityManager();
    }

    @AfterEach
    void tearDown() {
        TorpedoMagic.clear();
        if (em != null && em.isOpen()) {
            em.close();
        }
    }

    // Task 1: Case-insensitive filter + sort
    @Test
    void task1_filterAndSort() {
        // BEGIN TORPEDO 1
        List<String> torpedo = Torpedo.query(Book.class, (s, b) -> {
            s.where(b.getTitle()).ilike().any("java");
            s.orderBy(asc(b.getTitle()));
            return s.select(b.getTitle());
        }).list(em);
        // END TORPEDO 1

        // BEGIN CRITERIA 1
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<String> cq = cb.createQuery(String.class);
        Root<Book> root = cq.from(Book.class);
        cq.select(root.get("title"))
                .where(cb.like(cb.lower(root.get("title")), "%java%"))
                .orderBy(cb.asc(root.get("title")));
        List<String> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 1

        assertEquals(criteria, torpedo);
        assertEquals(List.of("Java Persistence 101"), torpedo);
    }

    // Task 2: Optional multi-filter search screen
    @Test
    void task2_dynamicSearchFilters() {
        String titleSearch = "jpa";
        Integer minPages = 100;
        BookStatus status = null;
        BigDecimal maxPrice = new BigDecimal("50.00");

        // BEGIN TORPEDO 2
        List<String> torpedo = Torpedo.query(Book.class, (s, b) -> {
            s.ifPresent(titleSearch, q -> s.where(b.getTitle()).ilike().any(q))
                    .ifPresent(minPages, p -> s.where(b.getPages()).gte(p))
                    .ifPresent(status, st -> s.where(b.getStatus()).eq(st))
                    .ifPresent(maxPrice, pr -> s.where(b.getPrice()).lte(pr));
            s.orderBy(asc(b.getTitle()));
            return s.select(b.getTitle());
        }).list(em);
        // END TORPEDO 2

        // BEGIN CRITERIA 2
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<String> cq = cb.createQuery(String.class);
        Root<Book> root = cq.from(Book.class);
        List<Predicate> predicates = new ArrayList<>();
        if (titleSearch != null && !titleSearch.isBlank()) {
            predicates.add(cb.like(cb.lower(root.get("title")), "%" + titleSearch.toLowerCase() + "%"));
        }
        if (minPages != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("pages"), minPages));
        }
        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (maxPrice != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
        }
        cq.select(root.get("title"))
                .where(predicates.toArray(Predicate[]::new))
                .orderBy(cb.asc(root.get("title")));
        List<String> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 2

        assertEquals(criteria, torpedo);
        assertEquals(List.of("Draft Notes on JPA"), torpedo);
    }

    // Task 3: Inner join + Java record DTO projection
    @Test
    void task3_joinRecordProjection() {
        // BEGIN TORPEDO 3
        List<BookSummary> torpedo = Torpedo.query(Book.class, (s, b) -> {
            Author a = s.innerJoin(b.getAuthor());
            s.where(b.getStatus()).eq(BookStatus.PUBLISHED);
            s.orderBy(asc(b.getTitle()));
            return s.selectNew(BookSummary.class, b.getId(), b.getTitle(), a.getName());
        }).list(em);
        // END TORPEDO 3

        // BEGIN CRITERIA 3
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<BookSummary> cq = cb.createQuery(BookSummary.class);
        Root<Book> root = cq.from(Book.class);
        Join<Book, Author> author = root.join("author", JoinType.INNER);
        cq.select(cb.construct(BookSummary.class, root.get("id"), root.get("title"), author.get("name")))
                .where(cb.equal(root.get("status"), BookStatus.PUBLISHED))
                .orderBy(cb.asc(root.get("title")));
        List<BookSummary> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 3

        assertEquals(criteria, torpedo);
        assertEquals(3, torpedo.size());
    }

    // Task 4: Fetch join (avoiding N+1)
    @Test
    void task4_fetchJoin() {
        // BEGIN TORPEDO 4
        List<Book> torpedo = Torpedo.query(Book.class, (s, b) -> {
            s.leftJoinFetch(b.getAuthor());
            s.orderBy(asc(b.getTitle()));
            return s.select(b);
        }).list(em);
        // END TORPEDO 4

        // BEGIN CRITERIA 4
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Book> cq = cb.createQuery(Book.class);
        Root<Book> root = cq.from(Book.class);
        root.fetch("author", JoinType.LEFT);
        cq.select(root).orderBy(cb.asc(root.get("title")));
        List<Book> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 4

        assertEquals(criteria.stream().map(Book::getTitle).toList(),
                torpedo.stream().map(Book::getTitle).toList());
        assertEquals(4, torpedo.size());
    }

    // Task 5: Group by + Having + Aggregate Order By
    @Test
    void task5_groupByHavingOrderBy() {
        // BEGIN TORPEDO 5
        List<Object[]> torpedo = Torpedo.query(Book.class, (s, b) -> {
            Author a = s.innerJoin(b.getAuthor());
            s.groupBy(a.getName()).having(count(b)).gte(2L);
            s.orderBy(asc(a.getName()));
            return s.select(a.getName(), count(b));
        }).list(em);
        // END TORPEDO 5

        // BEGIN CRITERIA 5
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<Book> root = cq.from(Book.class);
        Join<Book, Author> author = root.join("author", JoinType.INNER);
        var bookCount = cb.count(root);
        cq.multiselect(author.get("name"), bookCount)
                .groupBy(author.get("name"))
                .having(cb.greaterThanOrEqualTo(bookCount, 2L))
                .orderBy(cb.asc(author.get("name")));
        List<Object[]> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 5

        assertEquals(criteria.size(), torpedo.size());
        for (int i = 0; i < criteria.size(); i++) {
            assertEquals(criteria.get(i)[0], torpedo.get(i)[0]);
            assertEquals(criteria.get(i)[1], torpedo.get(i)[1]);
        }
    }

    // Task 6: Correlated EXISTS subquery
    @Test
    void task6_correlatedExistsSubquery() {
        // BEGIN TORPEDO 6
        List<String> torpedo = Torpedo.query(Author.class, (s, a) -> {
            Query<Book> sub = s.subquery(Book.class, (sq, b) -> {
                sq.where(b.getAuthor()).eq(a).and(b.getPages()).gte(450);
                return sq.select(b);
            });
            s.exists(sub);
            s.orderBy(asc(a.getName()));
            return s.select(a.getName());
        }).list(em);
        // END TORPEDO 6

        // BEGIN CRITERIA 6
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<String> cq = cb.createQuery(String.class);
        Root<Author> author = cq.from(Author.class);
        Subquery<Long> sub = cq.subquery(Long.class);
        Root<Book> book = sub.from(Book.class);
        sub.select(book.get("id"))
                .where(cb.equal(book.get("author"), author),
                        cb.greaterThanOrEqualTo(book.get("pages"), 450));
        cq.select(author.get("name"))
                .where(cb.exists(sub))
                .orderBy(cb.asc(author.get("name")));
        List<String> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 6

        assertEquals(criteria, torpedo);
        assertEquals(List.of("Alice Martin", "Bob Chen"), torpedo);
    }

    // Task 7: Polymorphic TREAT filter
    @Test
    void task7_polymorphicTreat() {
        // BEGIN TORPEDO 7
        List<String> torpedo = Torpedo.query(Payment.class, (s, p) -> {
            CreditCardPayment card = s.treat(p, CreditCardPayment.class);
            s.where(card.getLastFour()).eq("4242");
            return s.select(card.getLastFour());
        }).list(em);
        // END TORPEDO 7

        // BEGIN CRITERIA 7
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<String> cq = cb.createQuery(String.class);
        Root<Payment> root = cq.from(Payment.class);
        Root<CreditCardPayment> card = cb.treat(root, CreditCardPayment.class);
        cq.select(card.get("lastFour"))
                .where(cb.equal(card.get("lastFour"), "4242"));
        List<String> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 7

        assertEquals(criteria, torpedo);
        assertEquals(List.of("4242"), torpedo);
    }

    // Task 8: CASE WHEN categorization
    @Test
    void task8_caseWhenExpression() {
        // BEGIN TORPEDO 8
        List<Object[]> torpedo = Torpedo.query(Book.class, (s, b) -> {
            var tier = caseWhen(s.condition(b.getPages()).gte(500)).then("LONG")
                    .otherwise("STANDARD");
            s.orderBy(asc(b.getTitle()));
            return s.select(b.getTitle(), tier);
        }).list(em);
        // END TORPEDO 8

        // BEGIN CRITERIA 8
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<Book> root = cq.from(Book.class);
        var tier = cb.<String>selectCase()
                .when(cb.greaterThanOrEqualTo(root.get("pages"), 500), "LONG")
                .otherwise("STANDARD");
        cq.multiselect(root.get("title"), tier)
                .orderBy(cb.asc(root.get("title")));
        List<Object[]> criteria = em.createQuery(cq).getResultList();
        // END CRITERIA 8

        assertEquals(criteria.size(), torpedo.size());
        for (int i = 0; i < criteria.size(); i++) {
            assertEquals(criteria.get(i)[0], torpedo.get(i)[0]);
            assertEquals(criteria.get(i)[1], torpedo.get(i)[1]);
        }
    }
}
