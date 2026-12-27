/**
 * Copyright (C) 2011 Xavier Jodoin (xavier@jodoin.me)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.torpedoquery.jpa;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

import jakarta.persistence.CacheRetrieveMode;
import jakarta.persistence.CacheStoreMode;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;

import org.torpedoquery.jpa.internal.query.CompositeQuery;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.pagination.KeysetCursor;
import org.torpedoquery.jpa.pagination.KeysetOrder;
import org.torpedoquery.jpa.pagination.KeysetPage;
import org.torpedoquery.jpa.pagination.KeysetPagination;

/**
 * Represents a constructed TorpedoQuery ready to be rendered to JPQL/HQL or
 * executed against a Jakarta Persistence {@link EntityManager}.
 *
 * @param <T> the query result element type
 */
public interface Query<T> extends ComparableFunction<T>, Cloneable {

    String getQuery();

    default String getQuery(AtomicInteger incrementor) {
        return getQuery();
    }

    /**
     * Renders the JPQL query string together with its bound parameter map for
     * fast logging, debugging, and DB-free unit tests.
     *
     * @return JPQL query string, with {@code " | params=..."} appended when parameters exist
     */
    default String toDebugString() {
        String ql = getQuery();
        Map<String, Object> params = getParameters();
        return params.isEmpty() ? ql : ql + " | params=" + params;
    }

    Map<String, Object> getParameters();

    List<ValueParameter<?>> getValueParameters();

    <E> List<E> map(EntityManager entityManager, Function<T, E> function);

    /**
     * Executes the query expecting at most one result using Jakarta Persistence 3.2
     * {@link TypedQuery#getSingleResultOrNull()}.
     *
     * @param entityManager the JPA entity manager
     * @return an {@link Optional} containing the single result, or empty if none matched
     */
    Optional<T> get(EntityManager entityManager);

    /**
     * Executes the query and returns all matching results.
     *
     * @param entityManager the JPA entity manager
     * @return list of matching results
     */
    List<T> list(EntityManager entityManager);

    /**
     * Executes a two-phase paginated query to avoid Hibernate's
     * {@code HHH90003004} in-memory pagination when collection {@code join fetch}
     * clauses are present.
     *
     * <p>Phase 1 selects the paginated root IDs using the query's filters and
     * ordering (with {@code fetch} stripped). Phase 2 hydrates the full entity
     * graph with all {@code join fetch} associations and preserves Phase 1 order.
     * If no collection fetch join is present, delegates directly to {@link #list(EntityManager)}.</p>
     *
     * @param entityManager the JPA entity manager
     * @return paginated list of matching entities in original sort order
     */
    default List<T> listTwoPhase(EntityManager entityManager) {
        return listTwoPhase(entityManager, null);
    }

    /**
     * Executes a two-phase paginated query using an explicit root ID property name.
     *
     * @param entityManager the JPA entity manager
     * @param idProperty    root entity {@code @Id} attribute name (or {@code null} to auto-detect)
     * @return paginated list of matching entities in original sort order
     */
    default List<T> listTwoPhase(EntityManager entityManager, String idProperty) {
        return list(entityManager);
    }

    /**
     * Executes deterministic keyset / cursor (seek) pagination over this query,
     * avoiding deep {@code OFFSET} scans.
     *
     * @param entityManager the JPA entity manager
     * @param pageSize      maximum items to return
     * @param cursor        cursor from previous page, or {@code null} for the first page
     * @param orders        sort keys (include a unique tie-breaker such as {@code id} last)
     * @return {@link KeysetPage} containing results and next/previous cursors
     */
    default KeysetPage<T> listKeyset(EntityManager entityManager,
                                     int pageSize,
                                     KeysetCursor cursor,
                                     KeysetOrder... orders) {
        return KeysetPagination.fetch(this, entityManager, pageSize, cursor, orders);
    }

    /**
     * Returns {@code true} when this query includes a collection or map {@code join fetch}.
     *
     * @return {@code true} if a collection fetch join is present
     */
    default boolean hasCollectionFetchJoin() {
        org.torpedoquery.core.QueryBuilder<?> root = getRootQueryBuilder();
        return root != null && root.hasCollectionFetchJoin();
    }

    /**
     * Executes the query and returns a {@link Stream} of results.
     *
     * @param entityManager the JPA entity manager
     * @return stream of matching results
     */
    Stream<T> stream(EntityManager entityManager);

    /**
     * Executes the query returning JPA {@link Tuple} rows.
     *
     * @param entityManager the JPA entity manager
     * @return list of tuples
     */
    List<Tuple> tupleList(EntityManager entityManager);

    /**
     * Executes a derived {@code count} query (stripping {@code order by} and
     * {@code fetch} joins) against the same filter criteria.
     *
     * @param entityManager the JPA entity manager
     * @return total matching row count
     */
    long count(EntityManager entityManager);

    /**
     * Returns {@code true} if at least one row matches this query.
     *
     * @param entityManager the JPA entity manager
     * @return {@code true} when at least one row matches
     */
    boolean exists(EntityManager entityManager);

    /**
     * Creates a configured JPA {@link TypedQuery} (with pagination, lock mode,
     * hints, flush mode, and bound parameters applied).
     *
     * @param entityManager the JPA entity manager
     * @return configured {@link TypedQuery}
     */
    TypedQuery<T> toTypedQuery(EntityManager entityManager);

    Query<T> setFirstResult(int startPosition);

    Query<T> setMaxResults(int maxResult);

    Optional<OnGoingLogicalCondition> condition();

    Query<T> setLockMode(LockModeType lockMode);

    Query<T> setHint(String name, Object value);

    Query<T> setFetchGraph(EntityGraph<?> graph);

    Query<T> setLoadGraph(EntityGraph<?> graph);

    Query<T> setFlushMode(FlushModeType flushMode);

    Query<T> setTimeout(int timeoutMillis);

    Query<T> setCacheRetrieveMode(CacheRetrieveMode mode);

    Query<T> setCacheStoreMode(CacheStoreMode mode);

    /**
     * Returns the inferred result class if available, or {@code null} when untyped.
     *
     * @return result class or {@code null}
     */
    default Class<T> getResultType() {
        return null;
    }

    default Integer getFirstResult() {
        return null;
    }

    default Integer getMaxResults() {
        return null;
    }

    default LockModeType getLockMode() {
        return null;
    }

    default FlushModeType getFlushMode() {
        return null;
    }

    default Map<String, Object> getHints() {
        return Map.of();
    }

    /**
     * Combines this query with {@code other} using JPA 3.2 {@code union}.
     *
     * @param other the right-hand query
     * @return combined query
     */
    default Query<T> union(Query<T> other) {
        return new CompositeQuery<>(this, "union", other);
    }

    /**
     * Combines this query with {@code other} using JPA 3.2 {@code union all}.
     *
     * @param other the right-hand query
     * @return combined query
     */
    default Query<T> unionAll(Query<T> other) {
        return new CompositeQuery<>(this, "union all", other);
    }

    /**
     * Combines this query with {@code other} using JPA 3.2 {@code intersect}.
     *
     * @param other the right-hand query
     * @return combined query
     */
    default Query<T> intersect(Query<T> other) {
        return new CompositeQuery<>(this, "intersect", other);
    }

    /**
     * Combines this query with {@code other} using JPA 3.2 {@code except}.
     *
     * @param other the right-hand query
     * @return combined query
     */
    default Query<T> except(Query<T> other) {
        return new CompositeQuery<>(this, "except", other);
    }

    /**
     * Generates a derived {@code count} JPQL query string (stripping {@code order by}
     * and {@code fetch} joins).
     *
     * @return count JPQL string
     */
    default String getCountQuery() {
        return getCountQuery(new AtomicInteger());
    }

    default String getCountQuery(AtomicInteger incrementor) {
        throw new UnsupportedOperationException("Count query generation is not supported for this query type");
    }

    /**
     * Returns the underlying root {@link org.torpedoquery.core.QueryBuilder},
     * when backed by a single-root query.
     *
     * @return root query builder or {@code null}
     */
    default org.torpedoquery.core.QueryBuilder<?> getRootQueryBuilder() {
        return null;
    }

    /**
     * Resets cached aliases and parameter names so the query can be rendered
     * safely as a standalone query or embedded as a subquery.
     */
    default void reset() {
        resetAliasesAndParams();
    }
}
