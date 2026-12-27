# AI Agents & 2.x Migration Guide

TorpedoQuery's zero-code-generation design works especially well with AI coding agents: agents read your JPA entity classes directly and write `Book::getTitle` or `book.getTitle()` without hallucinating missing `QBook` / `Book_` metamodel classes or running APT build steps.

Because years of training data still contain TorpedoQuery 2.x examples (`javax.persistence`, `dyn(new Dto(...))`, bare `ThreadLocal` calls), this page gives both humans and coding agents the exact **TorpedoQuery 3.1.0** resources and guardrails.

## LLM-Ready Documentation

- **`llms.txt`:** [https://xavierjodoin.com/torpedoquery/llms.txt](https://xavierjodoin.com/torpedoquery/llms.txt) — concise index and quick reference.
- **`llms-full.txt`:** [https://xavierjodoin.com/torpedoquery/llms-full.txt](https://xavierjodoin.com/torpedoquery/llms-full.txt) — complete single-file Markdown reference covering core, `RefQuery`, pagination, `TorpedoGuard`, Hibernate 7, Spring Data JPA 4, and Kotlin DSL.
- **In-JAR reference:** `META-INF/llms.txt` is bundled inside `org.torpedoquery` so agents inspecting dependency jars see 3.1.0 idioms directly.

## Install the Official Agent Skill

```bash
npx skills add xjodoin/torpedoquery
```

The skill lives at [`skills/torpedoquery/SKILL.md`](https://github.com/xjodoin/torpedoquery/blob/master/skills/torpedoquery/SKILL.md) and teaches coding agents the exact 3.1.0 coordinates, canonical patterns, DB-free JPQL assertion testing, and guardrail usage.

## Recommended 3.1.0 Choices for AI Agents

- **GraalVM Native Image / `final` classes / Java `record`s:** use `Torpedo.ref(Entity.class)` / `RefQuery` (zero ByteBuddy proxies, zero `ThreadLocal`).
- **Kotlin projects:** use `torpedoquery-kotlin` (`torpedoQuery<Book> { ... }`) with `KProperty1` references — no `kotlin-allopen` required.
- **`@OneToMany` / `@ElementCollection` pagination:** always use `query.listTwoPhase(entityManager)` (or `SpringDataTorpedo.findPage` / `repo.findPageRef`, which auto-switch to two-phase).
- **Deep feeds & API pagination:** use `KeysetPagination` / `KeysetCursor` (URL-safe Base64) or Spring Data 4 `Window<T>` / `KeysetScrollPosition`.
- **Spring Boot 4 / Spring Data JPA 4:** enable `TorpedoJpaRepositoryImpl` as `repositoryBaseClass` and extend `TorpedoJpaRepository<T, ID>`.
- **Tests & CI safety:** wrap generated query tests in `try (var s = TorpedoGuard.scoped(TorpedoGuard.Policy.strict())) { ... }` to catch collection fetch pagination, unbounded `list()`, and unescaped `LIKE`/`ILIKE` automatically.

## Canonical 2.x → 3.x DO / DON'T Table

| DO (TorpedoQuery 3.1) | DON'T (Legacy 2.x / Trap) |
|---|---|
| `jakarta.persistence.*` | `javax.persistence.*` |
| `Torpedo.ref(Book.class)` or `Torpedo.query(Book.class, (s, b) -> ...)` | Static `from(...)` without executing / cleaning up |
| `selectNew(BookSummary.class, ...)` | `dyn(new BookSummary(...))` |
| `s.treat(payment, CreditCardPayment.class)` | `extend(...)` (legacy alias) |
| `query.listTwoPhase(em)` for collection `join fetch` + pagination | Calling `list(em)` with collection fetch + `setMaxResults` (`HHH90003004`) |
| `KeysetPagination.fetch(...)` / `Window<T>` for deep pages | Deep `setFirstResult(100_000)` `OFFSET` scans |
| `where(b.getTitle()).ilike().anyEscaped(input)` | Unescaped `any(input)` on untrusted search terms |
| `delete(b).where(...).execute(em)` (or `.allowUnfiltered()`) | Unfiltered bulk `delete`/`update` (now throws!) |
| `RefQuery` or `s.stringPath(a, Author::getAddress, AddressRecord::city)` | Calling proxy getters on `final` `@Embeddable` / Java `record` |
| `torpedoquery-kotlin` for Kotlin entities | Expecting ByteBuddy to proxy a `final` root `@Entity` |
| `s.joinMap(b.getMetadata())` | `innerJoin(b.getMetadata())` on `Map<String, String>` |
| `where(b.getField()).isNull()` | `where(b.getField()).eq(null)` |
| `s.exists(s.subquery(...))` / `RefQuery.exists(sub)` | Implicit ThreadLocal root for correlated `EXISTS` |

## DB-Free Verification Loop

Agents can verify generated JPQL and bound parameters in milliseconds with zero Hibernate or database startup:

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

// Inspect JPQL + parameters in one call:
System.out.println(query.toDebugString());
```

## Self-Healing Exceptions

Common proxy-recording mistakes, unfiltered bulk `DELETE`/`UPDATE` calls, and `TorpedoGuard` violations throw actionable `TorpedoQueryException` messages explaining both what failed and the exact fix (e.g., `listTwoPhase(em)`, `.allowUnfiltered()`, `.anyEscaped(...)`, `path(...)`/`stringPath(...)`, or `.isNull()`).
