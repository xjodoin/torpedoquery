# TorpedoQuery 3.0

Type-safe, zero-code-generation query builder for **Jakarta Persistence 3.2** and **Hibernate ORM 7.x**, maintained by [Xavier Jodoin](https://xavierjodoin.com).

**Site:** [https://xavierjodoin.com/torpedoquery/](https://xavierjodoin.com/torpedoquery/) | **Source:** [github.com/xjodoin/torpedoquery](https://github.com/xjodoin/torpedoquery)

- **Java 17+** baseline with **ByteBuddy** proxies (no `javax.persistence`, no Javassist, no `java.desktop`).
- **Strict JPQL 3.2 compliance** verified end-to-end against Hibernate ORM 7.4 (`hibernate.jpa.compliance.query=true`).
- **Optional modules** for Hibernate 7 power features (`torpedoquery-hibernate`) and Spring Data JPA 4 (`torpedoquery-spring-data`).
- **Benchmarked** with JMH against JPA Criteria API and raw JPQL.

## Quick Example

```java
import static org.torpedoquery.jpa.Torpedo.*;

Book b = from(Book.class);
Author a = innerJoin(b.getAuthor());
where(b.getTitle()).ilike().any("jpa")
    .and(b.getPages()).gte(200);
orderBy(desc(b.getPublishedDate()).nullsLast());

List<BookSummary> summaries = selectNew(
    BookSummary.class, b.getId(), b.getTitle(), a.getName()
).list(entityManager);
```

See [Installation](getting-started/installation.md) and [Quick Start](getting-started/quick-start.md) to get started.
