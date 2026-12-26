# TorpedoQuery 3.0

Type-safe, zero-code-generation query builder for **Jakarta Persistence 3.2** and **Hibernate ORM 7.x**, maintained by [Xavier Jodoin](https://xavierjodoin.com).

**Site:** [https://xavierjodoin.com/torpedoquery/](https://xavierjodoin.com/torpedoquery/) | **Source:** [github.com/xjodoin/torpedoquery](https://github.com/xjodoin/torpedoquery)

- **Java 17+** baseline with **ByteBuddy** proxies (no `javax.persistence`, no Javassist, no `java.desktop`).
- **Strict JPQL 3.2 compliance** verified end-to-end against Hibernate ORM 7.4 (`hibernate.jpa.compliance.query=true`).
- **Optional modules** for Hibernate 7 power features (`torpedoquery-hibernate`) and Spring Data JPA 4 (`torpedoquery-spring-data`).
- **Benchmarked** with JMH against JPA Criteria API and raw JPQL.
- **AI-agent ready** — zero codegen, [`llms.txt`](llms.txt), [`llms-full.txt`](llms-full.txt), self-healing errors, and an installable Agent Skill (`npx skills add xjodoin/torpedoquery`). See [AI Agents & Migration](ai-agents.md).

## Quick Example

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
import org.torpedoquery.jpa.Torpedo;

List<BookSummary> summaries = Torpedo.query(Book.class, (s, b) -> {
    Author a = s.innerJoin(b.getAuthor());
    s.where(b.getTitle()).ilike().anyEscaped("jpa")
     .and(b.getPages()).gte(200);
    s.orderBy(desc(b.getPublishedDate()).nullsLast());
    return s.selectNew(BookSummary.class, b.getId(), b.getTitle(), a.getName());
}).list(entityManager);
```

See [Installation](getting-started/installation.md) and [Quick Start](getting-started/quick-start.md) to get started.
