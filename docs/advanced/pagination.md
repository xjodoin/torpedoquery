# Two-Phase & Keyset Pagination

TorpedoQuery **3.1.0** solves the two biggest JPA/Hibernate pagination problems out of the box:

1. **Two-Phase Collection Fetch Pagination** — eliminates Hibernate's `HHH90003004: firstResult/maxResults specified with collection fetch; applying in memory`.
2. **Keyset / Cursor Pagination** — eliminates slow deep `OFFSET` scans with deterministic lexicographic seek predicates and opaque Base64 cursors.

## 1. Two-Phase Collection Fetch Pagination

When you combine a collection `join fetch` (`@OneToMany`, `@ManyToMany`, `@ElementCollection`) with `setFirstResult` / `setMaxResults`, Hibernate normally loads **every matching row into JVM memory** and slices in Java.

Call `.listTwoPhase(entityManager)` instead of `.list(entityManager)`:

```java
RefQuery<Book> rq = RefQuery.from(Book.class);
rq.root().leftJoinFetchCollection(Book::getTags, String.class);
rq.orderBy(rq.root().get(Book::getTitle).asc());

List<Book> page = rq.select()
        .setFirstResult(20)
        .setMaxResults(10)
        .listTwoPhase(entityManager);
```

How it works:

1. **Phase 1 (ID Query):** Selects only the paginated root entity IDs using your filters and ordering, with `fetch` stripped. When `orderBy` references non-ID columns, TorpedoQuery generates a SQL-standard `GROUP BY` including the bare ordering expressions so it works cleanly on H2, PostgreSQL, MySQL, Oracle, and SQL Server.
2. **Phase 2 (Hydration Query):** Executes `select distinct root from Entity root <full fetch joins> where root.id in (:__torpedo_ids)` with no `LIMIT`/`OFFSET`.
3. **Order Preservation:** Re-orders the hydrated entities in memory to match the exact order returned by Phase 1.

If the query has **no** collection fetch join, `listTwoPhase(em)` delegates directly to `list(em)` (single query).

### Composite `@Id` Support

TorpedoQuery auto-detects the single `@Id` attribute from the JPA metamodel. For entities with composite IDs, pass an explicit attribute name:

```java
query.listTwoPhase(entityManager, "myId");
```

### Automatic `count(distinct ...)` & Spring Data Integration

- `query.count(entityManager)` automatically emits `count(distinct alias)` whenever any collection/map join is present, keeping `Page.getTotalElements()` accurate.
- `SpringDataTorpedo.findPage(...)` and `SpringDataTorpedo.findSlice(...)` automatically switch to `listTwoPhase(entityManager)` whenever `query.hasCollectionFetchJoin()` is `true` and `pageable.isPaged()`.

## 2. Keyset / Cursor Pagination (Zero `OFFSET`)

For feeds, APIs, and large tables, deep `OFFSET` scans degrade linearly (`O(OFFSET + LIMIT)`). Use `KeysetPagination` for constant-time index seeks:

```java
import org.torpedoquery.jpa.pagination.KeysetCursor;
import org.torpedoquery.jpa.pagination.KeysetOrder;
import org.torpedoquery.jpa.pagination.KeysetPage;
import org.torpedoquery.jpa.pagination.KeysetPagination;

Query<Book> base = RefQuery.from(Book.class).select();

KeysetOrder[] orders = {
    KeysetOrder.desc(Book::getPublishedDate),
    KeysetOrder.desc(Book::getId) // unique tie-breaker!
};

// First page
KeysetPage<Book> page1 = KeysetPagination.fetch(base, entityManager, 20, null, orders);

// Serialize cursor for REST / GraphQL clients (URL-safe Base64, zero external JSON deps)
String nextToken = page1.hasNext() ? page1.getNextCursor().toBase64() : null;

// Next page
KeysetCursor cursor = KeysetCursor.fromBase64(nextToken);
KeysetPage<Book> page2 = KeysetPagination.fetch(base, entityManager, 20, cursor, orders);
```

TorpedoQuery generates a lexicographic seek predicate across all sort keys:

```sql
where (book_0.publishedDate < :__ks_0
   or (book_0.publishedDate = :__ks_0 and book_0.id < :__ks_1))
order by book_0.publishedDate desc, book_0.id desc
```

It fetches `pageSize + 1` rows (no `OFFSET`, no `COUNT(*)` query) to compute `hasNext`, `nextCursor`, and `previousCursor`.

### Supported Cursor Value Types

`KeysetCursor.toBase64()` / `fromBase64(...)` natively encodes:
`String`, `Long`, `Integer`, `Double`, `Float`, `BigDecimal`, `Boolean`, `LocalDate`, `LocalDateTime`, `Instant`, `UUID`, `Enum`, and `null`.

### Spring Data `Window<T>` & `KeysetScrollPosition`

In `torpedoquery-spring-data`, use `SpringDataTorpedo.findWindow(...)` (or `repo.findWindowRef(...)`) for native Spring Data 4 scrolling — both forward and backward! See [Spring Data JPA 4 Integration](spring-data.md).
