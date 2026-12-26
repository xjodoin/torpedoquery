package org.torpedoquery.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.torpedoquery.jpa.Torpedo.*;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.it.model.AddressRecord;
import org.torpedoquery.jpa.it.model.Author;
import org.torpedoquery.jpa.it.model.Book;
import org.torpedoquery.jpa.it.model.BookStatus;
import org.torpedoquery.jpa.it.model.BookSummary;

class TorpedoV3UnitTest {

    @AfterEach
    void cleanup() {
        TorpedoMagic.clear();
    }

    @Test
    void groupByMustAppearBeforeOrderBy() {
        Book book = from(Book.class);
        groupBy(book.getStatus());
        orderBy(desc(count(book)).nullsLast());
        Query<Object[]> query = select(book.getStatus(), count(book));

        assertEquals(
                "select book_0.status, count(book_0) from Book book_0 group by book_0.status order by count(book_0) desc nulls last",
                query.getQuery());
    }

    @Test
    void paginationDefaultsAreNullNotZero() {
        Book book = from(Book.class);
        Query<Book> query = select(book);
        assertNull(query.getFirstResult());
        assertNull(query.getMaxResults());
    }

    @Test
    void arrayAndEnumWithBodyGettersDoNotCrashProxy() {
        Book book = from(Book.class);
        where(book.getStatus()).eq(BookStatus.PUBLISHED)
                .and(book.getCoverData()).isNotNull();
        Query<Book> query = select(book);
        assertEquals(
                "select book_0 from Book book_0 where book_0.status = :status_1 and book_0.coverData is not null",
                query.getQuery());
        assertEquals(BookStatus.PUBLISHED, query.getParameters().get("status_1"));
    }

    @Test
    void emptyAndOrIterablesReturnEmptyConditionNotNull() {
        OnGoingLogicalCondition emptyAnd = and(Collections.emptyList());
        OnGoingLogicalCondition emptyOr = or(Collections.emptyList());
        assertNotNull(emptyAnd);
        assertNotNull(emptyOr);

        Book book = from(Book.class);
        where(emptyAnd);
        assertEquals("select book_0 from Book book_0", select(book).getQuery());
    }

    @Test
    void emptyInAndNotInAreSafe() {
        Book book = from(Book.class);
        where(book.getTitle()).in(List.of());
        Query<Book> q1 = select(book);
        assertEquals("select book_0 from Book book_0 where 1 = 0", q1.getQuery());
        assertTrue(q1.getParameters().isEmpty());

        Book book2 = from(Book.class);
        where(book2.getTitle()).notIn(List.of());
        Query<Book> q2 = select(book2);
        assertEquals("select book_0 from Book book_0 where 1 = 1", q2.getQuery());
        assertTrue(q2.getParameters().isEmpty());
    }

    @Test
    void subqueryCanBeInspectedBeforeEmbeddingWithoutAliasCollision() {
        Book inner = from(Book.class);
        where(inner.getTitle()).eq("sub");
        Query<Long> subQuery = select(inner.getId());

        // Inspect subquery before embedding
        assertEquals("select book_0.id from Book book_0 where book_0.title = :title_1", subQuery.getQuery());

        Book outer = from(Book.class);
        where(outer.getTitle()).eq("main").and(outer.getId()).in(subQuery);
        Query<Book> outerQuery = select(outer);

        assertEquals(
                "select book_0 from Book book_0 where book_0.title = :title_1 and book_0.id in ( select book_2.id from Book book_2 where book_2.title = :title_3 )",
                outerQuery.getQuery());
        assertEquals("main", outerQuery.getParameters().get("title_1"));
        assertEquals("sub", outerQuery.getParameters().get("title_3"));
    }

    @Test
    void emptyLogicalConditionSupportsChainingMultipleConditions() {
        Book book = from(Book.class);
        OnGoingLogicalCondition dynamic = condition();
        dynamic.and(book.getTitle()).eq("A").and(book.getPages()).gt(100);
        where(dynamic);
        Query<Book> query = select(book);
        assertEquals(
                "select book_0 from Book book_0 where ( book_0.title = :title_1 and book_0.pages > :pages_2 )",
                query.getQuery());
    }

    @Test
    void selectNewWithRecordDoesNotAllocateDummyInstance() {
        Book book = from(Book.class);
        Author author = innerJoin(book.getAuthor());
        Query<BookSummary> query = selectNew(BookSummary.class, book.getId(), book.getTitle(), author.getName());
        assertEquals(
                "select new org.torpedoquery.jpa.it.model.BookSummary(book_0.id, book_0.title, author_1.name) from Book book_0 inner join book_0.author author_1",
                query.getQuery());
        assertEquals(BookSummary.class, query.getResultType());
    }

    @Test
    void likeEscapeAndIlikeGeneratePortableJpql() {
        Book book = from(Book.class);
        where(book.getTitle()).like().anyEscaped("50%_off")
                .and(book.getTitle()).ilike().startsWith("jpa")
                .and(book.getTitle()).eqIgnoreCase("HELLO");
        Query<Book> query = select(book);
        assertEquals(
                "select book_0 from Book book_0 where book_0.title like :title_1 escape '\\' and lower(book_0.title) like lower(:title_2) and lower(book_0.title) = lower(:title_3)",
                query.getQuery());
        assertEquals("%50\\%\\_off%", query.getParameters().get("title_1"));
        assertEquals("jpa%", query.getParameters().get("title_2"));
        assertEquals("HELLO", query.getParameters().get("title_3"));
    }

    @Test
    void joinFetchGeneratesFetchAndStripsItForCount() {
        Book book = from(Book.class);
        leftJoinFetch(book.getAuthor());
        Query<Book> query = select(book);
        assertEquals("select book_0 from Book book_0 left join fetch book_0.author", query.getQuery());
        assertEquals("select count(book_0) from Book book_0 left join book_0.author author_1", query.getCountQuery());
    }

    @Test
    void embeddableRecordPathNavigation() {
        Author author = from(Author.class);
        where(stringPath(author, Author::getAddress, AddressRecord::city)).eq("Montreal");
        Query<Author> query = select(author);
        assertEquals("select author_0 from Author author_0 where author_0.address.city = :city_1", query.getQuery());
        assertEquals("Montreal", query.getParameters().get("city_1"));
    }

    @Test
    void scopedSessionDoesNotLeakOrClobberEnclosingContext() {
        Book outerBook = from(Book.class);
        where(outerBook.getTitle()).eq("outer");

        Query<Author> innerQuery = Torpedo.query(Author.class, (s, a) -> {
            s.where(a.getName()).eq("Alice");
            return s.select(a);
        });
        assertEquals("select author_0 from Author author_0 where author_0.name = :name_1", innerQuery.getQuery());

        Query<Book> outerQuery = select(outerBook);
        assertEquals("select book_0 from Book book_0 where book_0.title = :title_1", outerQuery.getQuery());
        assertEquals("outer", outerQuery.getParameters().get("title_1"));

        TorpedoMagic.clear();
        assertNull(TorpedoMagic.getQuery());
        assertFalse(TorpedoMagic.isInSession());
    }
}
