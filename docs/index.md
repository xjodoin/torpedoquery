# TorpedoQuery 3.1

Type-safe, zero-code-generation query builder for **Java 17+**, **Kotlin**, **Jakarta Persistence 3.2**, **Hibernate ORM 7.x**, and **Spring Data JPA 4.x**, maintained by [Xavier Jodoin](https://xavierjodoin.com).

**Site:** [https://xavierjodoin.com/torpedoquery/](https://xavierjodoin.com/torpedoquery/) | **Source:** [github.com/xjodoin/torpedoquery](https://github.com/xjodoin/torpedoquery)

## Highlights in 3.1.0

- **Zero-Proxy GraalVM Native Image API (`Torpedo.ref` / `RefQuery`)** — method references, zero ByteBuddy/Objenesis at runtime, works on `final` classes, Java `record`s, and Kotlin `data class`es. [Read guide →](advanced/ref-api-graalvm.md)
- **Two-Phase Collection Fetch & Keyset Pagination** — eliminates Hibernate `HHH90003004` via `listTwoPhase(em)` and deep `OFFSET` scans via `KeysetPagination` / Base64 `KeysetCursor`. [Read guide →](advanced/pagination.md)
- **Drop-In Spring Data JPA 4 Repository & Hibernate 7 Helpers** — `TorpedoJpaRepository`, `TorpedoRepository`, Spring Data `Window<T>` scrolling, and `HibernateTorpedo.listRef` for `StatelessSession`. [Read guide →](advanced/spring-data.md)
- **AI-Safe Query Guardrails (`TorpedoGuard`)** — unfiltered bulk `delete`/`update` protection (`.allowUnfiltered()`) plus `OFF`/`WARN`/`STRICT` read guardrails. [Read guide →](advanced/guardrails.md)
- **First-Class Kotlin DSL (`torpedoquery-kotlin`)** — idiomatic zero-proxy `KProperty1` infix DSL without `kotlin-allopen`. [Read guide →](advanced/kotlin-dsl.md)
- **AI-agent ready** — zero codegen, [`llms.txt`](llms.txt), [`llms-full.txt`](llms-full.txt), self-healing errors, and an installable Agent Skill (`npx skills add xjodoin/torpedoquery`). [Read guide →](ai-agents.md)

## Quick Example

```java
// Zero-proxy RefQuery (works on final classes & GraalVM Native Image)
RefQuery<Book> rq = Torpedo.ref(Book.class);
EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);
rq.where(Book::getTitle).ilike().anyEscaped("jpa");
rq.where(Book::getPages).gte(200);
rq.orderBy(rq.root().get(Book::getPublishedDate).desc().nullsLast());

List<BookSummary> summaries = rq.selectNew(
        BookSummary.class,
        rq.root().get(Book::getId),
        rq.root().get(Book::getTitle),
        author.get(Author::getName)
).list(entityManager);
```

See [Installation](getting-started/installation.md) and [Quick Start](getting-started/quick-start.md) to get started.
