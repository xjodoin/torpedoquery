# Spring Data JPA 4 & Hibernate 7 Integration

TorpedoQuery **3.1.0** provides drop-in Spring Data JPA 4 repository integration (no `EntityManager` injection required) and scoped Hibernate 7 helpers for `Session` and `StatelessSession`.

## Maven Coordinates

```xml
<!-- Spring Data JPA 4 repository fragment & adapters -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-spring-data</artifactId>
    <version>3.1.0</version>
</dependency>

<!-- Hibernate ORM 7 extensions (ilike, window functions, filter, CTE, StatelessSession) -->
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-hibernate</artifactId>
    <version>3.1.0</version>
</dependency>
```

## Drop-In `TorpedoJpaRepository` (Recommended for Spring Boot 4)

Enable `TorpedoJpaRepositoryImpl` once as the global `repositoryBaseClass`:

```java
@SpringBootApplication
@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
```

Then extend `TorpedoJpaRepository<T, ID>` on any repository interface:

```java
public interface BookRepository extends TorpedoJpaRepository<Book, Long> {
    // Keep all your standard JpaRepository methods and derived queries!
}
```

Now call TorpedoQuery directly from your services using either **zero-proxy `RefQuery`** (`*Ref` methods) or **scoped `TorpedoSession`** lambdas:

```java
// Zero-proxy RefQuery
Page<Book> page = bookRepository.findPageRef(
    PageRequest.of(0, 20, Sort.by("publishedDate").descending()),
    rq -> {
        rq.root().leftJoinFetchCollection(Book::getTags, String.class);
        rq.ifPresent(search, (q, s) -> q.where(Book::getTitle).ilike().anyEscaped(s));
    }
);

// Scoped TorpedoSession
Optional<Book> one = bookRepository.findOne((s, book) ->
    s.where(book.getTitle()).eq("Java Persistence 101")
);

// Spring Data 4 Window / Keyset scrolling (zero OFFSET)
Sort sort = Sort.by(Sort.Order.asc("pages"), Sort.Order.asc("id"));
Window<Book> w1 = bookRepository.findWindowRef(ScrollPosition.keyset(), 20, sort, rq -> {});
Window<Book> w2 = bookRepository.findWindowRef(w1.positionAt(w1.size() - 1), 20, sort, rq -> {});

// Custom DTO projection
List<BookSummary> summaries = bookRepository.query(s -> {
    Book b = s.from(Book.class);
    s.where(b.getPages()).gte(200);
    return s.selectNew(BookSummary.class, b.getTitle(), b.getPages());
});
```

## Standalone Fragment (`TorpedoRepositorySupport`)

If you prefer not to set a global `repositoryBaseClass`, extend `TorpedoRepositorySupport<T>` for a specific repository:

```java
public interface BookRepository extends JpaRepository<Book, Long>, TorpedoRepository<Book> {}

class BookRepositoryImpl extends TorpedoRepositorySupport<Book> {
    BookRepositoryImpl(EntityManager entityManager) {
        super(Book.class, entityManager);
    }
}
```

## Available `TorpedoRepository<T>` Methods

- `findAll(BiConsumer<TorpedoSession, T>)` / `findAllRef(Consumer<RefQuery<T>>)`
- `findOne(...)` / `findOneRef(...)`
- `findPage(Pageable, ...)` / `findPageRef(Pageable, ...)` — auto two-phase when collection fetch joins are present!
- `findSlice(Pageable, ...)` / `findSliceRef(Pageable, ...)` — auto two-phase, no `COUNT` query!
- `findWindow(ScrollPosition, int limit, Sort, ...)` / `findWindowRef(...)` — supports `KeysetScrollPosition` (forward & backward) and `OffsetScrollPosition`!
- `count(...)` / `countRef(...)` — auto `count(distinct ...)` for collection joins!
- `exists(...)` / `existsRef(...)`
- `query(Function<TorpedoSession, Query<R>>)` / `queryPage(Pageable, Function<TorpedoSession, Query<R>>)`

## Hibernate 7 Scoped Helpers (`StatelessSession` & Jakarta Data Companion)

Use Hibernate 7 / Jakarta Data 1.0 `@Find` repositories for simple static queries, and drop down to `HibernateTorpedo` when you need dynamic filters on either `Session` or `StatelessSession`:

```java
// Zero-proxy RefQuery on StatelessSession
List<Book> results = HibernateTorpedo.listRef(Book.class, statelessSession, rq -> {
    rq.ifPresent(title, (q, t) -> q.where(Book::getTitle).ilike().anyEscaped(t));
    rq.orderByAsc(Book::getTitle);
});

// Scoped proxy session on Session or StatelessSession
Optional<Book> found = HibernateTorpedo.get(Book.class, session, (s, book) ->
    s.where(book.getId()).eq(id)
);
```
