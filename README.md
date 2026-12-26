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
    <version>3.0.0-SNAPSHOT</version>
</dependency>
```

### Example Queries

```java
import static org.torpedoquery.jpa.Torpedo.*;

// Simple query returning Optional<Book> (uses JPA 3.2 getSingleResultOrNull())
Book book = from(Book.class);
where(book.getTitle()).ilike().any("persistence");
orderBy(desc(book.getPublishedDate()).nullsLast());
Optional<Book> single = select(book).get(entityManager);

// Record DTO projection with inner join (no dummy object allocation)
Book b = from(Book.class);
Author a = innerJoin(b.getAuthor());
where(b.getStatus()).eq(BookStatus.PUBLISHED);
List<BookSummary> summaries = selectNew(
    BookSummary.class, b.getId(), b.getTitle(), a.getName()
).list(entityManager);

// Scoped session (recommended for virtual threads & thread pools)
List<Book> results = Torpedo.query(Book.class, (s, root) -> {
    s.leftJoinFetch(root.getAuthor());
    s.where(root.getPages()).gte(200);
    s.orderBy(asc(root.getTitle()));
    return s.select(root);
}).list(entityManager);

// Join returning Object[]
Entity entity = from(Entity.class);
SubEntity subEntity = innerJoin(entity.getSubEntities());
Query<Object[]> joinQuery = select(entity.getCode(), subEntity.getName());
```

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
