# AI-Safe Query Guardrails (`TorpedoGuard`)

TorpedoQuery **3.1.0** includes built-in runtime safety guardrails designed to catch common JPA/Hibernate bugs and AI-generated query mistakes before they reach production.

## 1. Unfiltered Bulk Mutation Protection (Always On)

Accidental `delete(book).execute(em)` or `update(book).set(...).execute(em)` without a `WHERE` clause wipes or overwrites an entire table.

In 3.1.0, `DeleteQuery.execute(em)` and `UpdateQuery.execute(em)` **refuse** to run without a `WHERE` predicate and throw a self-healing `TorpedoQueryException`:

> `Refusing to execute unfiltered bulk DELETE on Book. Add a .where(...) predicate, or call .allowUnfiltered() explicitly if you truly intend to delete every row.`

To intentionally affect every row, opt in explicitly:

```java
s.delete(book).allowUnfiltered().execute(entityManager);
s.update(book).set(book.getArchived(), true).allowUnfiltered().execute(entityManager);
```

You can also inspect programmatically with `deleteQuery.isUnfiltered()` / `updateQuery.isUnfiltered()`.

## 2. Read Query Guardrails (`TorpedoGuard`)

`TorpedoGuard` validates read queries against an immutable `Policy` in one of three modes:

- `Mode.OFF` — default (zero behavioral change for existing apps)
- `Mode.WARN` — logs actionable warnings via `java.lang.System.Logger` (no external logging dependency)
- `Mode.STRICT` — throws `TorpedoQueryException` with remediation instructions

### Built-In Rules

| Rule | What It Catches | Remediation |
|---|---|---|
| `forbidCollectionFetchPagination` | Collection `join fetch` + `setFirstResult`/`setMaxResults` via `list()`/`stream()` | Use `query.listTwoPhase(em)` or `SpringDataTorpedo.findPage(...)` |
| `requirePagination` | Unbounded `list()` / `stream()` without `setMaxResults(...)` | Add `setMaxResults(limit)` or use `KeysetPagination` |
| `requireEscapedLike` | Unescaped `.like()` / `.ilike()` missing `ESCAPE` | Use `.anyEscaped(...)`, `.startsWithEscaped(...)`, `.endsWithEscaped(...)`, or `.escape('\\')` |
| `maxPageSize` | `setMaxResults(n)` exceeding a configured ceiling | Lower requested page size |

### Presets & Custom Policies

```java
// Global application policy (e.g., in dev/staging/CI)
TorpedoGuard.setDefaultPolicy(TorpedoGuard.Policy.warn());

// Custom strict policy
TorpedoGuard.setDefaultPolicy(
    TorpedoGuard.Policy.builder(TorpedoGuard.Mode.STRICT)
        .forbidCollectionFetchPagination(true)
        .requirePagination(true)
        .requireEscapedLike(true)
        .maxPageSize(500)
        .build()
);
```

### Thread-Scoped Override (Ideal for Tests & Request Filters)

Use `try-with-resources` so policies never leak across threads or tests:

```java
try (TorpedoGuard.Scope ignored = TorpedoGuard.scoped(TorpedoGuard.Policy.strict())) {
    // Throws TorpedoQueryException on unsafe queries!
    List<Book> page = rq.select()
            .setFirstResult(0)
            .setMaxResults(20)
            .listTwoPhase(entityManager); // Allowed because two-phase pagination is safe!
}
```
