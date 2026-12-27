---
name: torpedoquery
description: Write, refactor, and test type-safe Jakarta Persistence 3.2 and Hibernate ORM 7 queries using TorpedoQuery 3.1 without code generation. Use when a Java/Kotlin project depends on org.torpedoquery, needs zero-proxy GraalVM-native queries, two-phase or keyset pagination, Spring Data JPA 4 TorpedoJpaRepository, TorpedoGuard guardrails, Kotlin KProperty1 DSL, DTO/record projections, CTEs, or window functions.
---

# TorpedoQuery 3.1 Skill

Write clean, 1-shot-compilable, strict-JPQL-3.2 queries with **TorpedoQuery 3.1.0** (zero codegen, zero annotation processors, Java 17+ & Kotlin).

Docs: https://xavierjodoin.com/torpedoquery/ | Full LLM reference: https://xavierjodoin.com/torpedoquery/llms-full.txt

## Maven / Gradle Coordinates (`3.1.0`)

```xml
<!-- Core: pure Jakarta Persistence 3.2 (zero Hibernate dependency) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>org.torpedoquery</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Optional: Hibernate ORM 7 extensions (ilike, window functions, FILTER, CTEs, StatelessSession) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-hibernate</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Optional: Spring Data JPA 4 repository fragment & adapters (Page, Slice, Window, Sort) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-spring-data</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Optional: Zero-proxy, GraalVM-native Kotlin KProperty1 DSL -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-kotlin</artifactId>
    <version>3.1.0</version>
</dependency>
```

## Choosing the Right API

- **Java + GraalVM / `final` classes / zero-proxy:** `Torpedo.ref(Entity.class)` / `RefQuery`
- **Kotlin:** `torpedoquery-kotlin` (`torpedoQuery<Book> { ... }`, no `kotlin-allopen` needed)
- **Classic fluent Java style:** `Torpedo.query(Entity.class, (s, root) -> ...)` (virtual-thread-safe `TorpedoSession`)
- **Spring Boot 4 / Spring Data JPA 4:** `@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)` + `extends TorpedoJpaRepository<Book, Long>`

## Canonical Recipes

### 1. Zero-Proxy `RefQuery` + Join + Record DTO Projection
```java
RefQuery<Book> rq = Torpedo.ref(Book.class);
EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);
rq.where(Book::getTitle).ilike().anyEscaped(search);
rq.where(author.get(Author::getAddress).then(AddressRecord::city)).eq("Montreal");
rq.orderBy(rq.root().get(Book::getPublishedDate).desc().nullsLast());

List<BookSummary> summaries = rq.selectNew(
        BookSummary.class,
        rq.root().get(Book::getId),
        rq.root().get(Book::getTitle),
        author.get(Author::getName)
).list(entityManager);
```

### 2. Two-Phase Collection Fetch Pagination (Prevents `HHH90003004`)
```java
RefQuery<Book> rq = RefQuery.from(Book.class);
rq.root().leftJoinFetchCollection(Book::getTags, String.class);
rq.orderBy(rq.root().get(Book::getTitle).asc());

List<Book> page = rq.select()
        .setFirstResult(0)
        .setMaxResults(20)
        .listTwoPhase(entityManager);
```

### 3. Keyset / Cursor Pagination (Zero `OFFSET`)
```java
KeysetOrder[] orders = {
    KeysetOrder.desc(Book::getPublishedDate),
    KeysetOrder.desc(Book::getId)
};
KeysetPage<Book> page1 = KeysetPagination.fetch(baseQuery, entityManager, 20, null, orders);
String nextToken = page1.hasNext() ? page1.getNextCursor().toBase64() : null;
KeysetPage<Book> page2 = KeysetPagination.fetch(
        baseQuery, entityManager, 20, KeysetCursor.fromBase64(nextToken), orders);
```

### 4. Drop-In Spring Data JPA 4 Repository & `Window<T>` Scrolling
```java
@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)
public interface BookRepository extends TorpedoJpaRepository<Book, Long> {}

Page<Book> page = bookRepository.findPageRef(pageable, rq -> {
    rq.root().leftJoinFetchCollection(Book::getTags, String.class);
    rq.ifPresent(search, (q, s) -> q.where(Book::getTitle).ilike().anyEscaped(s));
});

Sort sort = Sort.by(Sort.Order.asc("pages"), Sort.Order.asc("id"));
Window<Book> w1 = bookRepository.findWindowRef(ScrollPosition.keyset(), 20, sort, rq -> {});
Window<Book> w2 = bookRepository.findWindowRef(w1.positionAt(w1.size() - 1), 20, sort, rq -> {});

// Or standalone: SpringDataTorpedo.findPage(query, entityManager, pageable)
```

### 5. Kotlin DSL (`torpedoquery-kotlin`)
```kotlin
val page = torpedoQuery<Book> {
    val author = leftJoin(Book::author)
    leftJoinFetchCollection(Book::tags)
    where {
        ((Book::title containsEscaped "jpa_3") and (Book::pages between 100..500)) and
            ((author.path(Author::address) / Address::city) eq "Montreal")
    }
    orderBy(Book::publishedDate.desc().nullsLast(), Book::title.asc())
}.setFirstResult(0).setMaxResults(20).listTwoPhase(entityManager)
```

### 6. AI-Safe Guardrails (`TorpedoGuard`)
- Unfiltered `DeleteQuery.execute(em)` / `UpdateQuery.execute(em)` throw `TorpedoQueryException` unless `.allowUnfiltered()` is called.
- Wrap test suites in `TorpedoGuard.scoped(TorpedoGuard.Policy.strict())`:
```java
try (TorpedoGuard.Scope ignored = TorpedoGuard.scoped(TorpedoGuard.Policy.strict())) {
    List<Book> page = rq.select().setFirstResult(0).setMaxResults(20).listTwoPhase(entityManager);
}
```

### 7. Hibernate 7 Extensions (`torpedoquery-hibernate`)
```java
List<Sale> sales = HibernateTorpedo.listRef(Sale.class, statelessSession, rq -> {
    rq.where(Sale::getRegion).eq("EU");
    rq.orderByAsc(Sale::getProduct);
});
```

## DO / DON'T

| DO (TorpedoQuery 3.1.0) | DON'T (Legacy 2.x / bug) |
|---|---|
| `jakarta.persistence.*` | `javax.persistence.*` |
| `Torpedo.ref(Book.class)` or `Torpedo.query(Book.class, (s, b) -> ...)` | Calling `from(...)` without executing or closing |
| `listTwoPhase(em)` for collection `join fetch` + pagination | `list(em)` with collection fetch + `setMaxResults` (`HHH90003004`) |
| `KeysetPagination.fetch(...)` / `Window<T>` | Deep `OFFSET` scans |
| `selectNew(MyRecord.class, ...)` | `dyn(new MyRecord(...))` |
| `treat(parent, Subtype.class)` | `extend(parent, Subtype.class)` |
| `where(x).isNull()` | `where(x).eq(null)` |
| `where(s).ilike().anyEscaped(userInput)` | `any(userInput)` with untrusted `%`/`_` input |
| `delete(b).where(...).execute(em)` | Unfiltered bulk `delete`/`update` |
| `SpringDataTorpedo.findPage(query, em, pageable)` | Reversed argument order |
| `torpedoquery-kotlin` for Kotlin entities | Expecting ByteBuddy to proxy `final` Kotlin classes |

## DB-Free JPQL Unit Testing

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
```
