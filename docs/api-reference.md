# API Reference

This page provides a reference of TorpedoQuery's API and main classes. For detailed examples and use cases, refer to the specific documentation pages.

## Core Classes

### Torpedo

The `Torpedo` class is the main entry point for creating queries. It contains static methods for all the main query operations.

```java
import static org.torpedoquery.jpa.Torpedo.*;
```

#### Main Methods

| Method | Description |
|--------|-------------|
| `from(Class<T> entityClass)` | Creates a proxy for the specified entity class to start building a query |
| `select(Object... selects)` | Creates a query with the given selections |
| `where(Object object)` | Starts building a WHERE clause on the specified field |
| `condition()` | Creates an empty logical condition |
| `condition(Object object)` | Creates a logical condition on the specified field |
| `innerJoin(Object object)` | Creates an inner join with the specified relation |
| `leftJoin(Object object)` | Creates a left join with the specified relation |
| `rightJoin(Object object)` | Creates a right join with the specified relation |
| `with(OnGoingLogicalCondition condition)` | Adds a condition to a join (emits standard JPQL `ON` clause) |
| `with(Object value)` | Starts building a join condition on a joined relation (emits standard JPQL `ON` clause) |
| `groupBy(Object... groups)` | Creates a GROUP BY clause for the specified fields |
| `orderBy(Object... orders)` | Creates an ORDER BY clause for the specified fields |
| `extend(Object proxy, Class<T> subType)` | Alias for `treat(...)` (emits JPA 3.2 `treat(alias as Subclass)`) |
| `treat(Object proxy, Class<T> subType)` | Downcasts a polymorphic entity proxy using standard JPA 3.2 `treat(alias as Subclass)` |
| `selectNew(Class<R> dtoClass, Object... values)` | Record- and DTO-friendly constructor projection (no dummy instance allocation) |
| `innerJoinFetch(Object object)` / `leftJoinFetch(Object object)` / `rightJoinFetch(Object object)` | Fetch joins to prevent N+1 queries (automatically stripped in derived `count()` queries) |
| `joinMap(Map<K, V> map)` | Joins a `Map` element collection (including `Map<String, String>`) with type-safe `key()` / `value()` / `entry()` |
| `exists(Query<?> subQuery)` / `exists(Object owner, Query<?> subQuery)` | Correlated `EXISTS` subquery condition |
| `notExists(Query<?> subQuery)` / `notExists(Object owner, Query<?> subQuery)` | Correlated `NOT EXISTS` subquery condition |
| `not(OnGoingLogicalCondition condition)` | Unary logical negation (`not ( ... )`) |
| `caseWhen()` / `caseWhen(OnGoingLogicalCondition)` | Fluent `CASE WHEN ... THEN ... ELSE ... END` expression builder |
| `update(T proxy)` / `delete(T proxy)` | Type-safe bulk JPQL `UPDATE` and `DELETE` queries |
| `query(Class<T>, BiFunction<TorpedoSession, T, Query<R>>)` | Scoped, leak-free query builder for virtual threads and thread pools |
| `ref(Class<T>)` | Zero-proxy, GraalVM Native Image compatible `RefQuery<T>` builder (`final` classes & Java `record`s) |
| `path(...)` / `stringPath(...)` | Method-reference navigation for `@Embeddable` Java `record`s and `final` classes |
| `dyn(Object constructor)` | Creates a dynamic instantiation expression (for custom result mapping) |
| `param(Object value)` | Used inside dyn() to specify constructor parameters |
| `and(OnGoingLogicalCondition... conditions)` | Combines conditions with AND |
| `or(OnGoingLogicalCondition... conditions)` | Combines conditions with OR |

### TorpedoFunction

The `TorpedoFunction` class provides access to JPA/JPQL functions.

```java
import static org.torpedoquery.jpa.TorpedoFunction.*;
```

#### Available Functions

| Function | Description |
|----------|-------------|
| `count(Object value)` | COUNT function |
| `sum(Object value)` | SUM function |
| `min(Object value)` | MIN function |
| `max(Object value)` | MAX function |
| `avg(Object value)` | AVG function |
| `distinct(Object value)` | DISTINCT function |
| `coalesce(Object... values)` | COALESCE function |
| `length(Object value)` | LENGTH function |
| `lower(Object value)` | LOWER function |
| `upper(Object value)` | UPPER function |
| `trim(Object value)` | TRIM function |
| `substring(Object value, int start, int length)` | SUBSTRING function |
| `index(Object value)` | INDEX function |
| `function(String name, Class<?> returnType, Object... params)` | Generic function support |
| `constant(Object constant)` | Creates a constant value for use in operations |
| `operation(Object left)` | Starts an arithmetic operation |
| `asc(Object value)` | ASC ordering directive |
| `desc(Object value)` | DESC ordering directive |

### Query<T>

The `Query<T>` interface represents a compiled query ready for execution.

#### Methods

| Method | Description |
|--------|-------------|
| `Optional<T> get(EntityManager entityManager)` | Executes the query and returns at most one result via JPA 3.2 `getSingleResultOrNull()` |
| `List<T> list(EntityManager entityManager)` | Executes the query and returns a list of results |
| `List<T> listTwoPhase(EntityManager entityManager)` | Executes two-phase ID pagination when collection `join fetch` clauses are present (prevents Hibernate `HHH90003004`) |
| `List<T> listTwoPhase(EntityManager entityManager, String idProperty)` | Two-phase pagination with explicit root `@Id` property (for composite IDs) |
| `KeysetPage<T> listKeyset(EntityManager em, int pageSize, KeysetCursor cursor, KeysetOrder... orders)` | Zero-`OFFSET` keyset / cursor pagination with Base64-serializable cursors |
| `boolean hasCollectionFetchJoin()` | Returns `true` if the query contains a collection/map `join fetch` |
| `long count(EntityManager entityManager)` | Derived `count` query (strips `fetch` and `order by`; auto `count(distinct ...)` for collection joins) |
| `boolean exists(EntityManager entityManager)` | Fast existence check (`setMaxResults(1)`) |
| `String getQuery()` | Returns the generated HQL/JPQL query string |
| `Map<String, Object> getParameters()` | Returns the parameter map for the query |
| `String toDebugString()` | Returns JPQL query string plus bound parameter map |
| `Optional<OnGoingLogicalCondition> condition()` | Returns the query's condition if it exists |

## TorpedoQuery 3.1.0 Additions

### Zero-Proxy `RefQuery` (`org.torpedoquery.jpa.ref`)

| Class / Method | Description |
|----------------|-------------|
| `RefQuery.from(Class<T>)` / `Torpedo.ref(Class<T>)` | Root zero-proxy query builder (zero ByteBuddy/Objenesis, zero `ThreadLocal`) |
| `EntityRef.get(SerializableFunction)` / `path(String)` | Typed `RefPath<V>` handle (supports `.then(...)` chaining for `@Embeddable` Java `record`s) |
| `EntityRef.innerJoin` / `leftJoin` / `rightJoin` (+ `Fetch` & `Collection` variants) | Single-valued and collection/map association joins with optional `.on(...)` |
| `RefQuery.where(...)` / `whereCollection(...)` / `andGroup(...)` / `orGroup(...)` / `not(...)` | Conditions wrapping TorpedoQuery's native `ConditionBuilder` AST |
| `RefQuery.ifPresent(value, action)` / `when(cond, action)` | Dynamic optional filters |
| `RefQuery.exists(sub)` / `notExists(sub)` | Correlated `EXISTS` / `NOT EXISTS` subqueries |
| `RefQuery.select()` / `selectDistinct()` / `select(RefPath...)` / `selectNew(Class<R>, RefPath...)` | Entity, tuple, and record/DTO constructor projections |

### Pagination (`org.torpedoquery.jpa.pagination`)

| Class / Method | Description |
|----------------|-------------|
| `KeysetPagination.fetch(query, em, pageSize, cursor, orders...)` | Forward/backward lexicographic seek pagination without `OFFSET` |
| `KeysetCursor.of(map)` / `toBase64()` / `fromBase64(token)` | URL-safe Base64 cursor encoding (zero external JSON dependencies) |
| `KeysetOrder.asc(...)` / `desc(...)` | Keyset sort key (supports `SerializableFunction` or property path) |
| `KeysetPage<T>` | Result container (`getContent()`, `hasNext()`, `getNextCursor()`, `getPreviousCursor()`) |

### AI-Safe Guardrails (`org.torpedoquery.jpa.TorpedoGuard`)

| API | Description |
|-----|-------------|
| `DeleteQuery.allowUnfiltered()` / `UpdateQuery.allowUnfiltered()` | Explicit opt-in required to execute bulk `DELETE` / `UPDATE` without `WHERE` |
| `TorpedoGuard.Policy.off()` / `warn()` / `strict()` | Built-in read-query guardrail presets (`Mode.OFF`, `WARN`, `STRICT`) |
| `TorpedoGuard.Policy.builder(mode)` | Fine-grained toggles: `forbidCollectionFetchPagination`, `requirePagination`, `requireEscapedLike`, `maxPageSize` |
| `TorpedoGuard.scoped(policy)` | Closeable per-thread guardrail override (safe for tests & filters) |

### Spring Data JPA 4 (`org.torpedoquery.spring.data`)

| Class / Method | Description |
|----------------|-------------|
| `TorpedoJpaRepository<T, ID>` / `TorpedoJpaRepositoryImpl<T, ID>` | Drop-in `@EnableJpaRepositories(repositoryBaseClass = TorpedoJpaRepositoryImpl.class)` |
| `TorpedoRepository<T>` / `TorpedoRepositorySupport<T>` | Standalone repository fragment (`findAll*`, `findOne*`, `findPage*`, `findSlice*`, `findWindow*`, `count*`, `exists*`, `query`, `queryPage`) |
| `SpringDataTorpedo.findPage(query, em, pageable)` | Auto-switches to two-phase pagination when `query.hasCollectionFetchJoin()` |
| `SpringDataTorpedo.findPageTwoPhase(query, em, pageable, idProperty)` | Explicit two-phase pagination with custom `@Id` property |
| `SpringDataTorpedo.findWindow(query, em, position, limit, sort)` | Spring Data 4 `Window<T>` scrolling for `KeysetScrollPosition` & `OffsetScrollPosition` |

### Hibernate 7 Scoped Helpers (`org.torpedoquery.hibernate.HibernateTorpedo`)

| Method | Description |
|--------|-------------|
| `list(Class<T>, SharedSessionContract, BiConsumer<TorpedoSession, T>)` | Scoped dynamic query on `Session` or `StatelessSession` |
| `get(Class<T>, SharedSessionContract, BiConsumer<TorpedoSession, T>)` | Single-result scoped query on `Session` or `StatelessSession` |
| `listRef(Class<T>, SharedSessionContract, Consumer<RefQuery<T>>)` | Zero-proxy `RefQuery` on `Session` or `StatelessSession` |
| `getRef(Class<T>, SharedSessionContract, Consumer<RefQuery<T>>)` | Single-result zero-proxy `RefQuery` on `Session` or `StatelessSession` |

### Kotlin DSL (`org.torpedoquery.kotlin`)

| Entry Point | Description |
|-------------|-------------|
| `torpedoQuery<T> { ... }` | Zero-proxy `KProperty1` DSL returning `Query<T>` |
| `torpedoSelect<T, R> { ... }` | Zero-proxy DSL for custom projections (`selectNew<Dto>(...)`) |
| `Query<T>.listKeyset(em, pageSize, cursor, vararg orders)` | Kotlin extension for keyset / cursor pagination |

## Condition Interfaces

### OnGoingComparableCondition<T>

Interface for conditions on comparable values.

#### Methods

| Method | Description |
|--------|-------------|
| `OnGoingLogicalCondition eq(T value)` | Equality |
| `OnGoingLogicalCondition neq(T value)` | Inequality |
| `OnGoingLogicalCondition lt(T value)` | Less than |
| `OnGoingLogicalCondition lte(T value)` | Less than or equal |
| `OnGoingLogicalCondition gt(T value)` | Greater than |
| `OnGoingLogicalCondition gte(T value)` | Greater than or equal |
| `OnGoingLogicalCondition between(T start, T end)` | Between |
| `OnGoingLogicalCondition notBetween(T start, T end)` | Not between |
| `OnGoingLogicalCondition in(T... values)` | In a list of values |
| `OnGoingLogicalCondition in(Collection<T> values)` | In a collection |
| `OnGoingLogicalCondition in(Query<T> subQuery)` | In a subquery |
| `OnGoingLogicalCondition notIn(T... values)` | Not in a list of values |
| `OnGoingLogicalCondition notIn(Collection<T> values)` | Not in a collection |
| `OnGoingLogicalCondition notIn(Query<T> subQuery)` | Not in a subquery |

### OnGoingStringCondition

Interface for string-specific conditions.

#### Methods

| Method | Description |
|--------|-------------|
| `ValueOnGoingStringCondition like()` | Like comparison |
| `ValueOnGoingStringCondition notLike()` | Not like comparison |

### ValueOnGoingStringCondition

Interface for specifying like patterns.

#### Methods

| Method | Description |
|--------|-------------|
| `OnGoingLogicalCondition any(String value)` | %value% |
| `OnGoingLogicalCondition startsWith(String value)` | value% |
| `OnGoingLogicalCondition endsWith(String value)` | %value |

### OnGoingCollectionCondition

Interface for collection-specific conditions.

#### Methods

| Method | Description |
|--------|-------------|
| `OnGoingLogicalCondition isEmpty()` | Collection is empty |
| `OnGoingLogicalCondition isNotEmpty()` | Collection is not empty |
| `OnGoingLogicalCondition memberOf(Object value)` | Value is a member of collection |
| `OnGoingComparableCondition<Integer> size()` | Collection size |

### OnGoingLogicalCondition

Interface for logical conditions that can be combined.

#### Methods

| Method | Description |
|--------|-------------|
| `OnGoingLogicalCondition and(Object value)` | AND with another condition |
| `OnGoingLogicalCondition or(Object value)` | OR with another condition |
| `boolean isEmpty()` | Check if the condition is empty |

## Examples

### Basic Query

```java
// Import static methods
import static org.torpedoquery.jpa.Torpedo.*;
import static org.torpedoquery.jpa.TorpedoFunction.*;

// Create a query
Entity entity = from(Entity.class);
where(entity.getCode()).eq("test");
Query<Entity> query = select(entity);

// Execute the query
EntityManager em = getEntityManager();
List<Entity> results = query.list(em);
```

### Complex Query

```java
// Create entity proxies
Entity entity = from(Entity.class);
SubEntity subEntity = innerJoin(entity.getSubEntities());

// Add conditions
where(entity.isActive()).eq(true)
    .and(subEntity.getCode()).like().startsWith("PREFIX_");

// Add grouping and aggregation
groupBy(entity.getName())
    .having(count(subEntity)).gt(5);

// Add ordering
orderBy(desc(count(subEntity)), entity.getName());

// Create and execute query
Query<Object[]> query = select(entity.getName(), count(subEntity));
List<Object[]> results = query.list(entityManager);
```

For more detailed examples and advanced usage, refer to the other documentation pages.