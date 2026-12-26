# AI Agents & 2.x Migration Guide

TorpedoQuery's zero-code-generation design works especially well with AI coding agents: agents read your JPA entity classes directly and write `book.getTitle()` without hallucinating missing `QBook` / `Book_` metamodel classes or running APT build steps.

Because years of training data still contain TorpedoQuery 2.x examples (`javax.persistence`, `dyn(new Dto(...))`, bare `ThreadLocal` calls), this page gives both humans and coding agents the exact **TorpedoQuery 3** resources and guardrails.

## LLM-Ready Documentation

- **`llms.txt`:** [https://xavierjodoin.com/torpedoquery/llms.txt](https://xavierjodoin.com/torpedoquery/llms.txt) — concise index and quick reference.
- **`llms-full.txt`:** [https://xavierjodoin.com/torpedoquery/llms-full.txt](https://xavierjodoin.com/torpedoquery/llms-full.txt) — complete single-file Markdown reference covering core, Hibernate 7, Spring Data JPA 4, and migration rules.
- **In-JAR reference (`3.0.2+`):** `META-INF/llms.txt` is bundled inside `org.torpedoquery` so agents inspecting dependency jars see 3.x idioms directly.

## Install the Official Agent Skill

```bash
npx skills add xjodoin/torpedoquery
```

The skill lives at [`skills/torpedoquery/SKILL.md`](https://github.com/xjodoin/torpedoquery/blob/master/skills/torpedoquery/SKILL.md) and teaches coding agents the exact 3.x coordinates, canonical `Torpedo.query(...)` patterns, DB-free JPQL assertion testing, and troubleshooting steps.

## Canonical 2.x → 3.x DO / DON'T Table

| DO (TorpedoQuery 3) | DON'T (Legacy 2.x / Trap) |
|---|---|
| `jakarta.persistence.*` | `javax.persistence.*` |
| `Torpedo.query(Book.class, (s, b) -> ...)` | Static `from(...)` without executing / cleaning up |
| `s.selectNew(BookSummary.class, ...)` | `dyn(new BookSummary(...))` |
| `s.treat(payment, CreditCardPayment.class)` | `extend(...)` (legacy alias) |
| `s.leftJoinFetch(b.getAuthor())` | Manual `join fetch` JPQL strings |
| `where(b.getTitle()).ilike().anyEscaped(input)` | Unescaped `any(input)` on untrusted search terms |
| `s.stringPath(a, Author::getAddress, AddressRecord::city)` | Calling getters on `final` `@Embeddable` / Java `record` |
| `s.joinMap(b.getMetadata())` | `innerJoin(b.getMetadata())` on `Map<String, String>` |
| `where(b.getField()).isNull()` | `where(b.getField()).eq(null)` |
| `s.exists(s.subquery(...))` / `Torpedo.exists(owner, sub)` | Implicit ThreadLocal root for correlated `EXISTS` |
| Enable Kotlin `kotlin-jpa` (`all-open`) for `@Entity` | Expecting ByteBuddy to proxy a `final` root `@Entity` |

## DB-Free Verification Loop

Agents can verify generated JPQL and bound parameters in milliseconds with zero Hibernate or database startup:

```java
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

// In 3.0.2+, inspect JPQL + parameters in one call:
System.out.println(query.toDebugString());
```

## Self-Healing Exceptions (`3.0.2+`)

Common proxy-recording mistakes now throw actionable `TorpedoQueryException` messages telling you both what failed and how to fix it (for example: switching to `path(...)`/`stringPath(...)` for `final`/record types, using `.isNull()` instead of `.eq(null)`, enabling `kotlin-jpa` for Kotlin `@Entity` classes, or wrapping literals with `constant(...)`).
