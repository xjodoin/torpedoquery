# Zero-Proxy RefQuery API & GraalVM Native Image

Starting in **TorpedoQuery 3.1.0**, `org.torpedoquery.jpa.ref.RefQuery` (also accessible via `Torpedo.ref(Entity.class)`) provides a **zero-proxy, zero-ThreadLocal** query API backed by Java `SerializableFunction` method references.

## Why RefQuery?

| Feature | `Torpedo.session()` (Proxy API) | `Torpedo.ref()` / `RefQuery` |
|---|---|---|
| ByteBuddy / Objenesis at runtime | Yes (subclasses entity types) | **No** |
| Works on `final` classes | No | **Yes** |
| Works on Java `record`s (`@Embeddable` & DTOs) | Via `path(...)` helpers | **Native** (`.then(...)` & `selectNew(...)`) |
| Works on Kotlin `data class`es without `all-open` | No | **Yes** (even better via `torpedoquery-kotlin`) |
| GraalVM Native Image compatible | Requires proxy hints | **Yes (zero runtime bytecode generation)** |
| Thread-local state | Scoped via `TorpedoSession` | **None** |

## Quick Example

```java
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.ref.EntityRef;
import org.torpedoquery.jpa.ref.RefQuery;

RefQuery<Book> rq = Torpedo.ref(Book.class);
EntityRef<Author> author = rq.root().innerJoin(Book::getAuthor, Author.class);

rq.where(Book::getTitle).ilike().anyEscaped("jpa_3");
rq.where(Book::getPages).gte(200);
rq.where(author, Author::getName).eq("Alice");
// Navigate @Embeddable Java record without creating a proxy or join
rq.where(author.get(Author::getAddress).then(AddressRecord::city)).eq("Montreal");

rq.orderBy(rq.root().get(Book::getPublishedDate).desc().nullsLast());

List<Book> books = rq.list(entityManager);
```

## DTO & Record Projections

```java
record BookSummary(String title, Integer pages) {}

List<BookSummary> summaries = rq.selectNew(
        BookSummary.class,
        rq.root().get(Book::getTitle),
        rq.root().get(Book::getPages)
).list(entityManager);
```

## Joins & Collection Fetch Joins

Use the dedicated collection join methods so TorpedoQuery knows accurately when a join multiplies rows (enabling automatic `count(distinct ...)` and two-phase pagination):

- Single-valued joins: `innerJoin`, `innerJoinFetch`, `leftJoin`, `leftJoinFetch`, `rightJoin`, `rightJoinFetch`
- Collection/Map joins: `innerJoinCollection`, `innerJoinFetchCollection`, `leftJoinCollection`, `leftJoinFetchCollection`, `rightJoinCollection`, `rightJoinFetchCollection`
- Join `ON` predicates: `author.on(scope -> scope.where(Author::getActive).eq(true))`

```java
RefQuery<Department> rq = RefQuery.from(Department.class);
rq.root().leftJoinFetchCollection(Department::getEmployees, Employee.class);
rq.orderByAsc(Department::getName);

// Safely paginates with zero HHH90003004 warning!
List<Department> page = rq.select()
        .setFirstResult(0)
        .setMaxResults(20)
        .listTwoPhase(entityManager);
```

## Dynamic Queries & Correlated Subqueries

```java
RefQuery<Book> rq = RefQuery.from(Book.class);
rq.ifPresent(searchTerm, (q, term) -> q.where(Book::getTitle).ilike().anyEscaped(term));
rq.when(onlyPublished, q -> q.where(Book::getStatus).eq(BookStatus.PUBLISHED));

// Grouped boolean logic
rq.where(scope -> scope
        .where(Book::getPages).gte(300)
        .or(rq.root().get(Book::getPrice), p -> p.lt(new BigDecimal("25.00")))
);

// Correlated EXISTS subquery
RefQuery<Review> sub = RefQuery.from(Review.class);
sub.where(Review::getBookId).eq(rq.root().get(Book::getId));
sub.where(Review::getRating).gte(4);
rq.exists(sub.select());
```

## Grouping, Having & Scalar Functions

`RefPath` supports `lower()`, `upper()`, `trim()`, `length()`, `count()`, `countDistinct()`, `sum()`, `avg()`, `min()`, `max()`, `distinct()`, and `coalesce(fallback)`:

```java
RefQuery<Book> rq = RefQuery.from(Book.class);
rq.groupBy(Book::getStatus);
rq.having(rq.root().get(Book::getId).count()).gt(5L);

List<Object[]> rows = rq.select(
        rq.root().get(Book::getStatus),
        rq.root().get(Book::getId).count(),
        rq.root().get(Book::getPages).avg()
).list(entityManager);
```

## GraalVM Native Image Notes

`torpedoquery-core` ships `META-INF/native-image/org.torpedoquery/org.torpedoquery/native-image.properties`.
When all queries in your application use `RefQuery` (or `torpedoquery-kotlin`), ByteBuddy and Objenesis are never invoked at runtime.
Register only your JPA entities and DTO projection records for reflection as required by Hibernate/JPA.
