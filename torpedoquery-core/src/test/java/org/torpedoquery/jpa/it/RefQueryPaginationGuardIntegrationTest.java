/**
 * Copyright (C) 2011 Xavier Jodoin (xavier@jodoin.me)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.torpedoquery.jpa.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.persistence.PersistenceConfiguration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.DeleteQuery;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.TorpedoGuard;
import org.torpedoquery.jpa.TorpedoSession;
import org.torpedoquery.jpa.UpdateQuery;
import org.torpedoquery.jpa.it.model.AddressRecord;
import org.torpedoquery.jpa.it.model.Author;
import org.torpedoquery.jpa.it.model.Book;
import org.torpedoquery.jpa.it.model.BookStatus;
import org.torpedoquery.jpa.it.model.Publisher;
import org.torpedoquery.jpa.pagination.KeysetCursor;
import org.torpedoquery.jpa.pagination.KeysetOrder;
import org.torpedoquery.jpa.pagination.KeysetPage;
import org.torpedoquery.jpa.pagination.KeysetPagination;
import org.torpedoquery.jpa.ref.EntityRef;
import org.torpedoquery.jpa.ref.RefQuery;

class RefQueryPaginationGuardIntegrationTest {

    private static EntityManagerFactory emf;
    private EntityManager em;

    record BookDto(String title, Integer pages) {}

    @BeforeAll
    static void setUp() {
        PersistenceConfiguration config = new PersistenceConfiguration("torpedo-31-it")
                .managedClass(Publisher.class)
                .managedClass(Author.class)
                .managedClass(Book.class)
                .property(PersistenceConfiguration.JDBC_URL, "jdbc:h2:mem:torpedo31;DB_CLOSE_DELAY=-1")
                .property(PersistenceConfiguration.JDBC_USER, "sa")
                .property(PersistenceConfiguration.JDBC_PASSWORD, "")
                .property("hibernate.hbm2ddl.auto", "create-drop")
                .property("hibernate.show_sql", "false");
        emf = Persistence.createEntityManagerFactory(config);

        EntityManager seed = emf.createEntityManager();
        seed.getTransaction().begin();
        Publisher pub = new Publisher("Manning", "USA");
        seed.persist(pub);

        Author alice = new Author("Alice", "alice@example.com", new AddressRecord("Montreal", "Canada", "H2X"));
        Author bob = new Author("Bob", "bob@example.com", new AddressRecord("Toronto", "Canada", "M5V"));

        Book b1 = new Book("Alpha JPA", 200, new BigDecimal("30"), LocalDate.of(2024, 1, 1), BookStatus.PUBLISHED, pub);
        b1.getTags().addAll(List.of("jpa", "perf"));
        alice.addBook(b1);

        Book b2 = new Book("Beta JPA", 200, new BigDecimal("35"), LocalDate.of(2024, 2, 1), BookStatus.PUBLISHED, pub);
        b2.getTags().add("jpa");
        alice.addBook(b2);

        Book b3 = new Book("Gamma Kotlin", 200, new BigDecimal("40"), LocalDate.of(2024, 3, 1), BookStatus.PUBLISHED, pub);
        b3.getTags().addAll(List.of("kotlin", "perf"));
        bob.addBook(b3);

        Book b4 = new Book("Delta Native", 350, new BigDecimal("45"), LocalDate.of(2024, 4, 1), BookStatus.PUBLISHED, pub);
        b4.getTags().add("perf");
        bob.addBook(b4);

        Book b5 = new Book("Epsilon Guide", 450, new BigDecimal("50"), LocalDate.of(2024, 5, 1), BookStatus.PUBLISHED, pub);
        b5.getTags().addAll(List.of("jpa", "kotlin"));
        alice.addBook(b5);

        seed.persist(alice);
        seed.persist(bob);
        seed.getTransaction().commit();
        seed.close();
    }

    @AfterAll
    static void tearDown() {
        if (emf != null && emf.isOpen()) emf.close();
    }

    @BeforeEach
    void openEm() {
        em = emf.createEntityManager();
    }

    @AfterEach
    void closeEm() {
        TorpedoGuard.reset();
        if (em != null && em.isOpen()) em.close();
    }

    @Test
    void refQueryEndToEndWithJoinRecordNavigationAndDtoProjection() {
        RefQuery<Book> rq = RefQuery.from(Book.class);
        EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);
        rq.where(author, Author::getName).eq("Alice");
        rq.where(author.get(Author::getAddress).then(AddressRecord::city)).eq("Montreal");
        rq.orderBy(rq.root().get(Book::getTitle).asc());

        List<BookDto> dtos = rq.selectNew(BookDto.class,
                rq.root().get(Book::getTitle),
                rq.root().get(Book::getPages)).list(em);
        assertEquals(3, dtos.size());
        assertEquals("Alpha JPA", dtos.get(0).title());
        assertEquals("Beta JPA", dtos.get(1).title());
        assertEquals("Epsilon Guide", dtos.get(2).title());
    }

    @Test
    void twoPhasePaginationAvoidsInMemoryCollectionFetchFootgunAndPreservesOrder() {
        RefQuery<Book> rq = RefQuery.from(Book.class);
        rq.root().leftJoinFetchCollection(Book::getTags, String.class);
        rq.orderBy(rq.root().get(Book::getTitle).asc());

        Query<Book> q = rq.select().setFirstResult(1).setMaxResults(2);
        assertTrue(q.hasCollectionFetchJoin());

        try (TorpedoGuard.Scope ignored = TorpedoGuard.scoped(TorpedoGuard.Policy.strict())) {
            assertThrows(TorpedoQueryException.class, () -> q.list(em));

            List<Book> page = q.listTwoPhase(em);
            assertEquals(2, page.size());
            assertEquals("Beta JPA", page.get(0).getTitle());
            assertEquals("Delta Native", page.get(1).getTitle());
            assertFalse(page.get(0).getTags().isEmpty());
            assertFalse(page.get(1).getTags().isEmpty());
        }
    }

    @Test
    void keysetPaginationTraversesAllRowsWithDuplicateSortKeysWithoutSkippingOrDuplicating() {
        RefQuery<Book> base = RefQuery.from(Book.class);
        Query<Book> baseQuery = base.select();

        KeysetOrder[] orders = {KeysetOrder.asc(Book::getPages), KeysetOrder.asc(Book::getId)};
        List<String> collected = new ArrayList<>();
        KeysetCursor cursor = null;
        int pages = 0;

        do {
            KeysetPage<Book> page = KeysetPagination.fetch(baseQuery, em, 2, cursor, orders);
            for (Book b : page.getContent()) {
                collected.add(b.getTitle());
            }
            cursor = page.getNextCursor();
            if (!page.hasNext()) {
                assertNull(cursor);
            } else {
                assertNotNull(cursor);
                cursor = KeysetCursor.fromBase64(cursor.toBase64());
            }
            pages++;
        } while (cursor != null);

        assertEquals(3, pages);
        assertEquals(5, collected.size());
        assertEquals(5, collected.stream().distinct().count());
        assertEquals("Delta Native", collected.get(3));
        assertEquals("Epsilon Guide", collected.get(4));
    }

    @Test
    void unfilteredBulkDeleteAndUpdateAreBlockedUnlessExplicitlyAllowed() {
        em.getTransaction().begin();
        try {
            try (TorpedoSession s = Torpedo.session()) {
                Book root = s.from(Book.class);
                DeleteQuery<Book> dq = s.delete(root);
                assertTrue(dq.isUnfiltered());
                assertThrows(TorpedoQueryException.class, () -> dq.execute(em));
            }
            try (TorpedoSession s = Torpedo.session()) {
                Book root = s.from(Book.class);
                UpdateQuery<Book> uq = s.update(root).set(root.getPages(), 999);
                assertTrue(uq.isUnfiltered());
                assertThrows(TorpedoQueryException.class, () -> uq.execute(em));
            }
            // Explicit opt-in succeeds
            try (TorpedoSession s = Torpedo.session()) {
                Book root = s.from(Book.class);
                int updated = s.update(root).set(root.getPages(), 500).allowUnfiltered().execute(em);
                assertEquals(5, updated);
            }
        } finally {
            em.getTransaction().rollback();
        }
    }
}
