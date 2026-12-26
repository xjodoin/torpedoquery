# Quick Start Guide

## Basic Setup (Recommended Scoped API)

Prefer `Torpedo.query(...)` in new code — it isolates query state safely across virtual threads, thread pools, and nested helper methods:

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
```

## Simple Select Query

```java
List<Book> books = Torpedo.query(Book.class, (s, book) ->
    s.select(book)
).list(entityManager);
```

Generated JPQL: `select book_0 from Book book_0`

## Single Result (`Optional<T>`)

Uses Jakarta Persistence 3.2 `getSingleResultOrNull()`:

```java
Optional<Book> result = Torpedo.query(Book.class, (s, book) -> {
    s.where(book.getTitle()).eq("Java Persistence 101");
    return s.select(book);
}).get(entityManager);
```

## Record / DTO Projections (`selectNew`)

```java
List<BookSummary> summaries = Torpedo.query(Book.class, (s, book) -> {
    Author author = s.innerJoin(book.getAuthor());
    return s.selectNew(BookSummary.class, book.getId(), book.getTitle(), author.getName());
}).list(entityManager);
```

## Fetch Joins (Avoiding N+1)

```java
List<Book> books = Torpedo.query(Book.class, (s, book) -> {
    s.leftJoinFetch(book.getAuthor());
    return s.select(book);
}).list(entityManager);
```

Generated JPQL: `select book_0 from Book book_0 left join fetch book_0.author`

## Grouping, Having, and Ordering

```java
List<Object[]> results = Torpedo.query(Book.class, (s, book) -> {
    Author author = s.innerJoin(book.getAuthor());
    s.groupBy(author.getName()).having(count(book)).gte(2L);
    s.orderBy(desc(count(book)), asc(author.getName()).nullsLast());
    return s.select(author.getName(), count(book));
}).list(entityManager);
```

Generated JPQL:
```sql
select author_1.name, count(book_0)
from Book book_0
inner join book_0.author author_1
group by author_1.name
having count(book_0) >= :function_2
order by count(book_0) desc,author_1.name asc nulls last
```

## Testing Queries Without a Database

TorpedoQuery builds JPQL and parameter maps without requiring Hibernate or an `EntityManager`, so unit tests run in milliseconds:

```java
Query<Book> query = Torpedo.query(Book.class, (s, book) -> {
    s.where(book.getTitle()).ilike().anyEscaped("jpa");
    s.orderBy(desc(book.getPublishedDate()).nullsLast());
    return s.select(book);
});

assertEquals(
    "select book_0 from Book book_0 where lower(book_0.title) like lower(:title_1) escape '!' order by book_0.publishedDate desc nulls last",
    query.getQuery()
);
assertEquals("%jpa%", query.getParameters().get("title_1"));

// In 3.0.2+, inspect JPQL + parameters together:
// query.toDebugString()
```
