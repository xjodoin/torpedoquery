# Kotlin DSL (`torpedoquery-kotlin`)

**TorpedoQuery 3.1.0** introduces a first-class, idiomatic Kotlin DSL module powered by `KProperty1` (`Book::title`) over TorpedoQuery's zero-proxy `RefQuery` engine:

- **Zero ByteBuddy proxies** at runtime
- **Works on `final` Kotlin classes & `data class`es** without `kotlin-allopen`
- **GraalVM Native Image compatible**
- **Full access** to two-phase pagination, keyset pagination, and `TorpedoGuard`

## Installation

### Maven

```xml
<dependency>
    <groupId>org.torpedoquery</groupId>
    <artifactId>torpedoquery-kotlin</artifactId>
    <version>3.1.0</version>
</dependency>
```

### Gradle (Kotlin DSL)

```kotlin
dependencies {
    implementation("org.torpedoquery:torpedoquery-kotlin:3.1.0")
}
```

## Quick Example

```kotlin
import org.torpedoquery.kotlin.*

val query = torpedoQuery<Book> {
    where {
        ((Book::title containsEscaped "jpa_3") and (Book::pages between 100..500)) or
            (Book::pages gt 1000)
    }
    orderBy(Book::publishedDate.desc().nullsLast(), Book::title.asc())
}

val books: List<Book> = query.list(entityManager)
```

## Joins, Collection Fetch & Nested Paths

Use `/` inside `where { ... }` to navigate nested `@Embeddable` objects (including Kotlin `data class`es) with zero joins or proxies:

```kotlin
val query = torpedoQuery<Book> {
    val author = leftJoin(Book::author)
    leftJoinFetchCollection(Book::tags)
    where {
        (author.path(Author::name) eq "Alice") and
            ((author.path(Author::address) / Address::city) eq "Montreal")
    }
    ifPresent(minPages) { min ->
        where { Book::pages gte min }
    }
    whenTrue(onlyPublished) {
        where { Book::status eq BookStatus.PUBLISHED }
    }
}.setFirstResult(0).setMaxResults(20)

// Automatically avoids Hibernate HHH90003004!
val page = query.listTwoPhase(entityManager)
```

## DTO Projections (`torpedoSelect`)

```kotlin
data class BookSummary(val title: String, val pages: Int)

val summaries: List<BookSummary> = torpedoSelect<Book, BookSummary> {
    where { Book::title containsEscaped "Kotlin" }
    selectNew<BookSummary>(Book::title, Book::pages)
}.list(entityManager)
```

## Correlated `EXISTS` Subqueries

```kotlin
val query = torpedoQuery<Book> {
    val titlePath = path(Book::title)
    whereExists<Author> {
        where { Author::name eq titlePath }
    }
}
```

## Keyset / Cursor Pagination Extension

```kotlin
val page = torpedoQuery<Book> {
    where { Book::pages gte 200 }
}.listKeyset(
    entityManager = entityManager,
    pageSize = 20,
    cursor = cursor,
    Book::pages.ascKey(),
    Book::id.ascKey()
)
```

## Available Infix Operators

- **Equality & nullability:** `eq`, `neq`, `eqIgnoreCase`, `isNull()`, `isNotNull()`
- **Comparisons & ranges:** `gt`, `gte`, `lt`, `lte`, `between (a..b)`
- **Set membership:** `inList`, `notInList`
- **LIKE / ILIKE:** `like`, `notLike`, `ilike`, `containsEscaped`, `startsWithEscaped`, `endsWithEscaped`
- **Collections:** `isEmptyCollection()`, `isNotEmptyCollection()`
- **Combinators:** `and`, `or`, `not(...)`
- **Dynamic helpers:** `ifPresent(value) { ... }`, `whenTrue(condition) { ... }`
- **Subqueries:** `exists(...)`, `notExists(...)`, `whereExists<T> { ... }`, `whereNotExists<T> { ... }`
