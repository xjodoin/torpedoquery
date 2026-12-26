# TorpedoQuery

[![Maven Central](https://img.shields.io/maven-central/v/org.torpedoquery/org.torpedoquery.svg)](https://central.sonatype.com/artifact/org.torpedoquery/org.torpedoquery)
[![Documentation](https://img.shields.io/badge/docs-xavierjodoin.com%2Ftorpedoquery-blue)](https://xavierjodoin.com/torpedoquery/)
[![License](https://img.shields.io/github/license/xjodoin/torpedoquery.svg)](https://github.com/xjodoin/torpedoquery/blob/master/LICENSE)

Type-safe, zero-code-generation query builder for **Jakarta Persistence 3.2** and **Hibernate ORM 7.x**.
Write refactoring-safe JPQL/HQL directly against your entity classes using Java 17+ — no annotation processors, no metamodel codegen, no string concatenation.

**Documentation:** [https://xavierjodoin.com/torpedoquery/](https://xavierjodoin.com/torpedoquery/) | **Maintained by:** [Xavier Jodoin](https://xavierjodoin.com)

## What's New in 3.0

- **Java 17+ & Jakarta Persistence 3.2** (`jakarta.persistence.*`, `TypedQuery<T>`, `getSingleResultOrNull()`, `stream()`, `Tuple`, `EntityGraph`, query hints, `UNION` / `UNION ALL` / `INTERSECT` / `EXCEPT`).
- **ByteBuddy Proxy Engine** (replaces legacy Javassist + removes `java.desktop` dependency) with weak ClassLoader-safe caching and fast no-arg constructor instantiation.
- **Strict JPQL 3.2 Compliance** — verified against Hibernate ORM 7.4 with `hibernate.jpa.compliance.query=true`:
  - `type(entity)` instead of `.class`
  - `size(collection)` instead of `.size`
  - `on` instead of `with`
  - `treat(entity as Subclass)` for polymorphic downcasting
  - Proper `GROUP BY` / `HAVING` before `ORDER BY` with `NULLS FIRST` / `NULLS LAST`
- **Modern Features**:
  - `selectNew(MyRecord.class, ...)` for Java `record` and DTO constructor projections
  - `innerJoinFetch` / `leftJoinFetch` / `rightJoinFetch` (automatically stripped for `count()`)
  - `exists` / `notExists`, `not(...)`, `like().anyEscaped(...)`, `ilike()`, `eqIgnoreCase()`
  - Safe empty `in(List.of())` (`1 = 0`) and `notIn(List.of())` (`1 = 1`)
  - `CASE WHEN ... THEN ... ELSE ... END` builder
  - JPA 3.1/3.2 functions: `id()`, `version()`, `cast()`, `nullif()`, `concat()`, `left()`, `right()`, `replace()`, `locate()`, `extract()`, `localDate()`, `localTime()`, `localDateTime()`, `abs()`, `sqrt()`, `mod()`, `ceiling()`, `floor()`, `round()`, `power()`, `exp()`, `ln()`, `sign()`
  - Bulk `update(entity)` and `delete(entity)`
  - `Torpedo.query(...)` / `TorpedoSession` leak-free scoped builder for virtual threads & thread pools
  - `path(...)` / `stringPath(...)` method-reference navigation for `@Embeddable` Java `record`s & `final` classes
  - `joinMap(...)` for `@ElementCollection` `Map<String, String>` associations
- **Optional Modules**:
  - `torpedoquery-hibernate` — native `ilike`, window functions (`rowNumber()`, `rank()`, `denseRank()`, `over(...)`), aggregate `FILTER (WHERE ...)`, CTEs, and `StatelessSession` / `SelectionQuery` execution
  - `torpedoquery-spring-data` — Spring Data JPA 4 `Page`, `Slice`, `Pageable`, and `Sort` adapters
  - `torpedoquery-benchmarks` — JMH benchmark suite comparing TorpedoQuery against JPA Criteria API and raw JPQL (see [BENCHMARKS.md](BENCHMARKS.md))

## Quick Start

### Maven

```xml
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>org.torpedoquery</artifactId>
    <version>3.0.1</version>
</dependency>
```

### Example Queries

Prefer the scoped `Torpedo.query(...)` API for virtual-thread-safe, leak-free query building:

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
import org.torpedoquery.jpa.Torpedo;

// Scoped query with case-insensitive search and optional filters
List<Book> results = Torpedo.query(Book.class, (s, b) -> {
    s.leftJoinFetch(b.getAuthor());
    s.ifPresent(search, q -> s.where(b.getTitle()).ilike().anyEscaped(q))
     .ifPresent(minPages, p -> s.where(b.getPages()).gte(p));
    s.orderBy(desc(b.getPublishedDate()).nullsLast());
    return s.select(b);
}).list(entityManager);

// Record DTO projection with inner join (no dummy object allocation)
List<BookSummary> summaries = Torpedo.query(Book.class, (s, b) -> {
    Author a = s.innerJoin(b.getAuthor());
    s.where(b.getStatus()).eq(BookStatus.PUBLISHED);
    return s.selectNew(BookSummary.class, b.getId(), b.getTitle(), a.getName());
}).list(entityManager);

// Fast DB-free JPQL unit test
Query<Book> query = Torpedo.query(Book.class, (s, b) -> {
    s.where(b.getTitle()).eq("Java Persistence 101");
    return s.select(b);
});
assertEquals("select book_0 from Book book_0 where book_0.title = :title_1", query.getQuery());
assertEquals("Java Persistence 101", query.getParameters().get("title_1"));
```

## AI Agents & LLM Docs

TorpedoQuery's zero-codegen design lets AI coding agents read your `@Entity` classes and generate valid queries on the first try — no `QBook` or `Book_` metamodel required.

- **Agent Skill:** `npx skills add xjodoin/torpedoquery` ([`skills/torpedoquery/SKILL.md`](skills/torpedoquery/SKILL.md))
- **`llms.txt`:** [https://xavierjodoin.com/torpedoquery/llms.txt](https://xavierjodoin.com/torpedoquery/llms.txt)
- **`llms-full.txt`:** [https://xavierjodoin.com/torpedoquery/llms-full.txt](https://xavierjodoin.com/torpedoquery/llms-full.txt)
- **Guide & 2.x → 3.x DO/DON'T table:** [https://xavierjodoin.com/torpedoquery/ai-agents/](https://xavierjodoin.com/torpedoquery/ai-agents/)

## Modules

| Module | Artifact ID | Purpose |
|---|---|---|
| `torpedoquery-core` | `org.torpedoquery` | Pure Jakarta Persistence 3.2 query builder (zero Hibernate dependency) |
| `torpedoquery-hibernate` | `torpedoquery-hibernate` | Hibernate ORM 7 extensions (window functions, `FILTER`, CTEs, `ilike`, `StatelessSession`) |
| `torpedoquery-spring-data` | `torpedoquery-spring-data` | Spring Data JPA 4 `Page`, `Slice`, `Pageable`, and `Sort` adapter |
| `torpedoquery-benchmarks` | `torpedoquery-benchmarks` | JMH latency & allocation benchmarks |

## Building & Testing

```bash
# Build all modules and run unit + Hibernate 7 integration tests
mvn clean verify

# Run JMH benchmarks
java -XX:+EnableDynamicAgentLoading -jar torpedoquery-benchmarks/target/benchmarks.jar -wi 2 -i 3 -f 1 -prof gc
```

## License

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE).
