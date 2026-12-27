# TorpedoQuery

[![Maven Central](https://img.shields.io/maven-central/v/org.torpedoquery/org.torpedoquery.svg)](https://central.sonatype.com/artifact/org.torpedoquery/org.torpedoquery)
[![Documentation](https://img.shields.io/badge/docs-xavierjodoin.com%2Ftorpedoquery-blue)](https://xavierjodoin.com/torpedoquery/)
[![License](https://img.shields.io/github/license/xjodoin/torpedoquery.svg)](https://github.com/xjodoin/torpedoquery/blob/master/LICENSE)

Type-safe, zero-code-generation query builder for **Java 17+**, **Kotlin**, **Jakarta Persistence 3.2**, **Hibernate ORM 7.x**, and **Spring Data JPA 4.x**.
Write refactoring-safe JPQL/HQL directly against your entity classes — no annotation processors, no metamodel codegen, no string concatenation.

**Documentation:** [https://xavierjodoin.com/torpedoquery/](https://xavierjodoin.com/torpedoquery/) | **Maintained by:** [Xavier Jodoin](https://xavierjodoin.com)

## What's New in 3.1.0

- **Zero-Proxy GraalVM Native Image API (`Torpedo.ref` / `RefQuery`)** — pure `SerializableFunction` method references, zero ByteBuddy/Objenesis at runtime, works on `final` classes, Java `record`s, and Kotlin `data class`es without `all-open` ([guide](docs/advanced/ref-api-graalvm.md)).
- **Two-Phase Collection Fetch Pagination + Keyset/Cursor Pagination** — `query.listTwoPhase(em)` eliminates Hibernate `HHH90003004`, `count()` auto-uses `count(distinct ...)`, and `KeysetPagination` / `KeysetCursor` (URL-safe Base64) avoids deep `OFFSET` scans ([guide](docs/advanced/pagination.md)).
- **Drop-In Spring Data JPA 4 Repository (`TorpedoJpaRepository` / `TorpedoRepository`)** — add `@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)` to run `findPageRef`, `findSliceRef`, `findWindowRef` (Spring Data `Window<T>` & `KeysetScrollPosition`), and DTO projections without injecting `EntityManager`, plus Hibernate 7 `StatelessSession` helpers ([guide](docs/advanced/spring-data.md)).
- **AI-Safe Query Guardrails (`TorpedoGuard`)** — unfiltered bulk `delete`/`update` is blocked by default unless `.allowUnfiltered()` is explicitly called; configurable `OFF`/`WARN`/`STRICT` policies catch collection fetch pagination, unbounded queries, oversized pages, and unescaped `LIKE`/`ILIKE` ([guide](docs/advanced/guardrails.md)).
- **First-Class Kotlin DSL (`torpedoquery-kotlin`)** — idiomatic zero-proxy `KProperty1` infix DSL (`Book::title containsEscaped "jpa"`, `Book::pages between 100..500`, `torpedoSelect<Book, BookSummary>`) built on `RefQuery` ([guide](docs/advanced/kotlin-dsl.md)).

## Quick Start

### Maven

```xml
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>org.torpedoquery</artifactId>
    <version>3.1.0</version>
</dependency>
```

Optional modules: `torpedoquery-hibernate`, `torpedoquery-spring-data`, `torpedoquery-kotlin` (all version `3.1.0`).

### Gradle

```kotlin
dependencies {
    implementation("org.torpedoquery:org.torpedoquery:3.1.0")
    implementation("org.torpedoquery:torpedoquery-kotlin:3.1.0") // Kotlin DSL
    implementation("org.torpedoquery:torpedoquery-spring-data:3.1.0") // Spring Data JPA 4
    implementation("org.torpedoquery:torpedoquery-hibernate:3.1.0") // Hibernate 7 extensions
}
```

### Example Queries

#### Zero-Proxy `RefQuery` (GraalVM Native Image & `final` classes)

```java
RefQuery<Book> rq = Torpedo.ref(Book.class);
EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);
rq.where(Book::getTitle).ilike().anyEscaped("jpa");
rq.where(author.get(Author::getAddress).then(AddressRecord::city)).eq("Montreal");
rq.orderBy(rq.root().get(Book::getPublishedDate).desc().nullsLast());

List<BookSummary> rows = rq.selectNew(
        BookSummary.class,
        rq.root().get(Book::getId),
        rq.root().get(Book::getTitle),
        author.get(Author::getName)
).list(entityManager);
```

#### Two-Phase Collection Fetch & Keyset Pagination

```java
// Eliminates Hibernate HHH90003004 on @OneToMany / @ElementCollection fetch joins
List<Book> page = rq.select().setFirstResult(0).setMaxResults(20).listTwoPhase(entityManager);

// Zero-OFFSET keyset / cursor pagination
KeysetPage<Book> ks = KeysetPagination.fetch(
        baseQuery, entityManager, 20, cursor,
        KeysetOrder.desc(Book::getPublishedDate), KeysetOrder.desc(Book::getId));
String nextToken = ks.hasNext() ? ks.getNextCursor().toBase64() : null;
```

#### Drop-In Spring Data JPA 4 Repository

```java
public interface BookRepository extends TorpedoJpaRepository<Book, Long> {}

Page<Book> page = bookRepository.findPageRef(pageable, rq -> {
    rq.root().leftJoinFetchCollection(Book::getTags, String.class);
    rq.ifPresent(search, (q, s) -> q.where(Book::getTitle).ilike().anyEscaped(s));
});
```

#### Kotlin DSL (`torpedoquery-kotlin`)

```kotlin
val books = torpedoQuery<Book> {
    where {
        (Book::title containsEscaped "jpa") and (Book::pages between 100..500)
    }
    orderBy(Book::publishedDate.desc().nullsLast())
}.list(entityManager)
```

#### Scoped Proxy API (`Torpedo.query(...)`)

```java
List<Book> results = Torpedo.query(Book.class, (s, b) -> {
    s.leftJoinFetch(b.getAuthor());
    s.ifPresent(search, q -> s.where(b.getTitle()).ilike().anyEscaped(q))
     .ifPresent(minPages, p -> s.where(b.getPages()).gte(p));
    s.orderBy(desc(b.getPublishedDate()).nullsLast());
    return s.select(b);
}).list(entityManager);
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
| `torpedoquery-core` | `org.torpedoquery` | Pure Jakarta Persistence 3.2 query builder: proxy API, zero-proxy `RefQuery`, two-phase & keyset pagination, `TorpedoGuard` |
| `torpedoquery-hibernate` | `torpedoquery-hibernate` | Hibernate ORM 7 extensions (window functions, `FILTER`, CTEs, `ilike`, `StatelessSession` helpers) |
| `torpedoquery-spring-data` | `torpedoquery-spring-data` | Spring Data JPA 4 `TorpedoJpaRepository`, `TorpedoRepository`, `Page`, `Slice`, `Window`, and auto two-phase pagination |
| `torpedoquery-kotlin` | `torpedoquery-kotlin` | Zero-proxy, GraalVM-native Kotlin `KProperty1` infix DSL |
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
