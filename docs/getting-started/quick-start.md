# Quick Start Guide

## Basic Setup

```java
import static org.torpedoquery.jpa.Torpedo.*;
```

## Simple Select Query

```java
Book book = from(Book.class);
Query<Book> query = select(book);
List<Book> books = query.list(entityManager);
```

Generated JPQL: `select book_0 from Book book_0`

## Single Result (`Optional<T>`)

Uses Jakarta Persistence 3.2 `getSingleResultOrNull()`:

```java
Book book = from(Book.class);
where(book.getTitle()).eq("Java Persistence 101");
Optional<Book> result = select(book).get(entityManager);
```

## Record / DTO Projections (`selectNew`)

```java
Book book = from(Book.class);
Author author = innerJoin(book.getAuthor());
List<BookSummary> summaries = selectNew(
    BookSummary.class, book.getId(), book.getTitle(), author.getName()
).list(entityManager);
```

## Fetch Joins (Avoiding N+1)

```java
Book book = from(Book.class);
leftJoinFetch(book.getAuthor());
List<Book> books = select(book).list(entityManager);
```

Generated JPQL: `select book_0 from Book book_0 left join fetch book_0.author`

## Grouping, Having, and Ordering

```java
Book book = from(Book.class);
Author author = innerJoin(book.getAuthor());
groupBy(author.getName()).having(count(book)).gte(2L);
orderBy(desc(count(book)), asc(author.getName()).nullsLast());
List<Object[]> results = select(author.getName(), count(book)).list(entityManager);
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

## Scoped Sessions (Virtual Threads & Thread Pools)

```java
List<Book> results = Torpedo.query(Book.class, (s, b) -> {
    s.where(b.getTitle()).ilike().any("jpa");
    s.orderBy(desc(b.getPublishedDate()).nullsLast());
    return s.select(b);
}).list(entityManager);
```
