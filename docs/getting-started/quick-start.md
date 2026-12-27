# Quick Start Guide

TorpedoQuery **3.1.0** offers three ergonomic ways to build type-safe queries:

1. **Zero-proxy `Torpedo.ref(...)` / `RefQuery`** — recommended for GraalVM Native Image, `final` classes, and Java `record`s.
2. **Kotlin DSL (`torpedoquery-kotlin`)** — idiomatic zero-proxy `KProperty1` infix DSL.
3. **Scoped proxy `Torpedo.query(...)`** — classic getter-recording fluent API, safe for virtual threads & thread pools.

## 1. Zero-Proxy `RefQuery` (Java 17+ / GraalVM)

```java
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.ref.EntityRef;
import org.torpedoquery.jpa.ref.RefQuery;

RefQuery<Book> rq = Torpedo.ref(Book.class);
EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);
rq.where(Book::getTitle).ilike().anyEscaped("jpa");
rq.where(author, Author::getName).eq("Alice");
rq.orderBy(rq.root().get(Book::getPublishedDate).desc().nullsLast());

List<BookSummary> summaries = rq.selectNew(
        BookSummary.class,
        rq.root().get(Book::getId),
        rq.root().get(Book::getTitle),
        author.get(Author::getName)
).list(entityManager);
```

See [Zero-Proxy RefQuery & GraalVM](../advanced/ref-api-graalvm.md).

## 2. Kotlin DSL (`torpedoquery-kotlin`)

```kotlin
import org.torpedoquery.kotlin.*

val books = torpedoQuery<Book> {
    where {
        (Book::title containsEscaped "jpa") and (Book::pages between 100..500)
    }
    orderBy(Book::publishedDate.desc().nullsLast())
}.list(entityManager)
```

See [Kotlin DSL](../advanced/kotlin-dsl.md).

## 3. Drop-In Spring Data JPA 4 Repository

```java
@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)
public class JpaConfig {}

public interface BookRepository extends TorpedoJpaRepository<Book, Long> {}

// In your service — no EntityManager needed!
Page<Book> page = bookRepository.findPageRef(pageable, rq -> {
    rq.root().leftJoinFetchCollection(Book::getTags, String.class);
    rq.ifPresent(search, (q, s) -> q.where(Book::getTitle).ilike().anyEscaped(s));
});
```

See [Spring Data JPA 4 & Hibernate 7](../advanced/spring-data.md).

## 4. Scoped Proxy API (`Torpedo.query`)

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;

List<Book> books = Torpedo.query(Book.class, (s, book) -> {
    s.leftJoinFetch(book.getAuthor());
    s.where(book.getTitle()).ilike().anyEscaped("jpa");
    s.orderBy(desc(book.getPublishedDate()).nullsLast());
    return s.select(book);
}).list(entityManager);
```

## Single Result (`Optional<T>`)

Uses Jakarta Persistence 3.2 `getSingleResultOrNull()`:

```java
RefQuery<Book> rq = Torpedo.ref(Book.class);
rq.where(Book::getTitle).eq("Java Persistence 101");
Optional<Book> result = rq.get(entityManager);
```

## Two-Phase Collection Fetch & Keyset Pagination

```java
// Safe pagination on @OneToMany / @ElementCollection fetch joins (no HHH90003004!)
List<Book> page = rq.select().setFirstResult(0).setMaxResults(20).listTwoPhase(entityManager);

// Zero-OFFSET keyset / cursor pagination
KeysetPage<Book> ks = KeysetPagination.fetch(
        baseQuery, entityManager, 20, cursor,
        KeysetOrder.desc(Book::getPublishedDate), KeysetOrder.desc(Book::getId));
```

See [Two-Phase & Keyset Pagination](../advanced/pagination.md).

## Testing Queries Without a Database

TorpedoQuery builds JPQL and parameter maps without requiring Hibernate or an `EntityManager`, so unit tests run in milliseconds:

```java
RefQuery<Book> rq = Torpedo.ref(Book.class);
rq.where(Book::getTitle).ilike().anyEscaped("jpa");
rq.orderByAsc(Book::getTitle);
Query<Book> query = rq.select();

assertEquals(
    "select book_0 from Book book_0 where lower(book_0.title) like lower(:title_1) escape '\\' order by book_0.title asc",
    query.getQuery()
);
assertEquals("%jpa%", query.getParameters().get("title_1"));
// Inspect JPQL + parameters together:
System.out.println(query.toDebugString());
```
