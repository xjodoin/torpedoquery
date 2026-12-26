---
name: torpedoquery
description: Write, refactor, and test type-safe Jakarta Persistence 3.2 and Hibernate ORM 7 queries using TorpedoQuery 3 without code generation. Use when a Java/Kotlin project depends on org.torpedoquery, needs dynamic JPA/Hibernate queries, DTO/record projections, fetch joins, subqueries, CTEs, window functions, or Spring Data JPA 4 pagination.
---

# TorpedoQuery 3 Skill

Write clean, 1-shot-compilable, strict-JPQL-3.2 queries with **TorpedoQuery 3** (zero codegen, zero annotation processors, Java 17+, ByteBuddy proxies).

Docs: https://xavierjodoin.com/torpedoquery/ | Full LLM reference: https://xavierjodoin.com/torpedoquery/llms-full.txt

## Maven / Gradle Coordinates

Current Maven Central release: **`3.0.1`**

```xml
<!-- Core: pure Jakarta Persistence 3.2 (zero Hibernate dependency) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>org.torpedoquery</artifactId>
    <version>3.0.1</version>
</dependency>

<!-- Optional: Hibernate ORM 7 extensions (native ilike, window functions, FILTER, CTEs, StatelessSession) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-hibernate</artifactId>
    <version>3.0.1</version>
</dependency>

<!-- Optional: Spring Data JPA 4 adapter (Page, Slice, Pageable, Sort) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-spring-data</artifactId>
    <version>3.0.1</version>
</dependency>
```

Gradle:
```groovy
implementation 'org.torpedoquery:org.torpedoquery:3.0.1'
```

> Version note: `Query.toDebugString()`, `OnGoingStringCondition` extending `OnGoingComparableCondition`, and `TorpedoSession` helpers (`subquery`, `exists`, `notExists`, `joinMap`, `path`, `stringPath`, `when`, `ifPresent`, `not`) are available in `3.0.2+`. On `3.0.1`, use static `Torpedo.exists(owner, sub)`, `Torpedo.path(...)`, `Torpedo.stringPath(...)`, `Torpedo.when(...)`, `Torpedo.ifPresent(...)`, `Torpedo.joinMap(...)`, and `Torpedo.not(...)`.

## Canonical Imports

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
```

Always prefer the scoped `Torpedo.query(Entity.class, (s, root) -> ...)` builder — it isolates query state safely across virtual threads, thread pools, and nested helper methods.

## Canonical Recipes

### 1. Dynamic search screen with optional filters
```java
List<Book> books = Torpedo.query(Book.class, (s, b) -> {
    s.ifPresent(titleFilter, q -> s.where(b.getTitle()).ilike().anyEscaped(q))
     .ifPresent(minPages, p -> s.where(b.getPages()).gte(p))
     .ifPresent(status, st -> s.where(b.getStatus()).eq(st));
    s.orderBy(desc(b.getPublishedDate()).nullsLast(), asc(b.getTitle()));
    return s.select(b);
}).setFirstResult(offset).setMaxResults(limit).list(entityManager);
```

### 2. Inner join + Java `record` DTO projection (`selectNew`)
```java
List<BookSummary> summaries = Torpedo.query(Book.class, (s, b) -> {
    Author a = s.innerJoin(b.getAuthor());
    s.where(b.getStatus()).eq(BookStatus.PUBLISHED);
    s.orderBy(asc(b.getTitle()));
    return s.selectNew(BookSummary.class, b.getId(), b.getTitle(), a.getName());
}).list(entityManager);
```

### 3. Single result (`Optional<T>` via JPA 3.2 `getSingleResultOrNull()`)
```java
Optional<Book> book = Torpedo.query(Book.class, (s, b) -> {
    s.where(b.getTitle()).eqIgnoreCase(title);
    return s.select(b);
}).get(entityManager);
```

### 4. Fetch join (avoids N+1, stripped automatically on `count()`)
```java
Query<Book> query = Torpedo.query(Book.class, (s, b) -> {
    s.leftJoinFetch(b.getAuthor());
    s.where(b.getStatus()).eq(BookStatus.PUBLISHED);
    return s.select(b);
});
long total = query.count(entityManager);
List<Book> page = query.setFirstResult(0).setMaxResults(20).list(entityManager);
```

### 5. Correlated `EXISTS` / `NOT EXISTS` subquery
```java
List<Author> authors = Torpedo.query(Author.class, (s, a) -> {
    Query<Book> sub = s.subquery(Book.class, (sq, b) -> {
        sq.where(b.getAuthor()).eq(a).and(b.getPages()).gte(400);
        return sq.select(b);
    });
    s.exists(sub);
    return s.select(a);
}).list(entityManager);
```

### 6. Final `@Embeddable` / Java `record` property navigation
Never call getters directly on a `final` `@Embeddable` or `record` returned by a proxy (JVM cannot subclass `final` types). Use `stringPath(...)` for `String` properties and `path(...)` for other types:
```java
s.where(s.stringPath(a, Author::getAddress, AddressRecord::city)).ilike().startsWith("Mont");
```

### 7. `@ElementCollection` `Map<String, String>` join
```java
MapJoin<String, String> meta = s.joinMap(b.getMetadata());
s.where(meta.key()).eq("edition").and(meta.value()).eq("3rd");
```

### 8. Grouping, `HAVING`, and `CASE WHEN`
```java
List<Object[]> rows = Torpedo.query(Book.class, (s, b) -> {
    Author a = s.innerJoin(b.getAuthor());
    s.groupBy(a.getName()).having(count(b)).gte(2L);
    s.orderBy(desc(count(b)), asc(a.getName()).nullsLast());
    return s.select(a.getName(), count(b));
}).list(entityManager);
```

### 9. Polymorphic `TREAT`
```java
List<String> lastFours = Torpedo.query(Payment.class, (s, p) -> {
    CreditCardPayment card = s.treat(p, CreditCardPayment.class);
    s.where(card.getLastFour()).eq("4242");
    return s.select(card.getLastFour());
}).list(entityManager);
```

### 10. Hibernate 7 extensions (`torpedoquery-hibernate`)
```java
// Native HQL ilike + StatelessSession
Sale s = Torpedo.from(Sale.class);
HibernateTorpedo.ilike(s.getProduct()).any("laptop");
List<Sale> sales = HibernateTorpedo.list(Torpedo.select(s), statelessSession);

// Window functions
WindowFunction<Long> rn = HibernateTorpedo.rowNumber()
        .partitionBy(s.getRegion()).orderBy(desc(s.getAmount()));

// Aggregate FILTER (WHERE ...)
var filtered = HibernateTorpedo.filter(count(s), Torpedo.condition(s.getAmount()).gte(min));

// CTE / Recursive CTE
CteQuery<String> cte = HibernateTorpedo
        .with("high_sales", new String[]{"region", "product"}, highValueQuery)
        .select("select hs.product from high_sales hs order by hs.product asc", String.class);
```

### 11. Spring Data JPA 4 pagination (`torpedoquery-spring-data`)
```java
Query<Book> query = Torpedo.query(Book.class, (s, b) -> {
    s.leftJoinFetch(b.getAuthor());
    s.ifPresent(status, st -> s.where(b.getStatus()).eq(st));
    return s.select(b);
});
Page<Book> page = SpringDataTorpedo.findPage(query, pageable, entityManager);
```

## DO / DON'T (Avoid 2.x Pretraining Traps)

| DO (TorpedoQuery 3) | DON'T (Legacy 2.x / bug) |
|---|---|
| `jakarta.persistence.*` | `javax.persistence.*` |
| `Torpedo.query(Entity.class, (s, e) -> ...)` | Calling `from(...)` without executing or closing |
| `selectNew(MyRecord.class, ...)` | `dyn(new MyRecord(...))` |
| `treat(parent, Subtype.class)` | `extend(parent, Subtype.class)` (legacy alias) |
| `where(x).isNull()` / `.isNotNull()` | `where(x).eq(null)` |
| `where(s).ilike().anyEscaped(userInput)` | `any(userInput)` with untrusted `%`/`_` input |
| `s.stringPath(e, E::getAddr, Addr::city)` | `e.getAddr().city()` on a `final`/record embeddable |
| `s.joinMap(e.getMetadata())` | `innerJoin(e.getMetadata())` on `Map<String, String>` |
| `s.exists(sub)` / `Torpedo.exists(owner, sub)` | Relying on implicit ThreadLocal root for correlated EXISTS |
| Enable `kotlin-jpa` / `all-open` for Kotlin `@Entity` | Expecting ByteBuddy to proxy a `final` root `@Entity` |

## DB-Free JPQL Unit Testing (Fast Verification Loop)

Verify generated JPQL and bound parameters in milliseconds with zero Hibernate/DB startup:

```java
@Test
void buildsExpectedFilterQuery() {
    Query<Book> query = Torpedo.query(Book.class, (s, b) -> {
        s.where(b.getTitle()).ilike().anyEscaped("jpa");
        s.orderBy(asc(b.getTitle()));
        return s.select(b);
    });
    assertEquals(
        "select book_0 from Book book_0 where lower(book_0.title) like lower(:title_1) escape '!' order by book_0.title asc",
        query.getQuery()
    );
    assertEquals("%jpa%", query.getParameters().get("title_1"));
}
```

## Troubleshooting Common Errors

| Exception / Symptom | Fix |
|---|---|
| `Cannot proxy final class ...` | Make root `@Entity` non-final (Kotlin: `kotlin-jpa` / `all-open` plugin). For `final` `@Embeddable` / Java `record`, use `path(...)` or `stringPath(...)`. |
| `Unsupported parameter: null` | Use `.isNull()` for null checks; use `path(...)` / `stringPath(...)` for `final`/record fields; ensure the object is a proxy from `from()`/`join()`. |
| `Unsupported parameter: <value> (<type>)` | Wrap literals passed directly to `select(...)` or functions with `constant(value)`. |
| `Unable to find an active TorpedoQuery root proxy` | Wrap the query in `Torpedo.query(Entity.class, (s, root) -> ...)` or call `Torpedo.from(Entity.class)` first. |
| Empty `in(List.of())` / `notIn(List.of())` | Safe in 3.0+: emits `1 = 0` / `1 = 1` automatically. |
