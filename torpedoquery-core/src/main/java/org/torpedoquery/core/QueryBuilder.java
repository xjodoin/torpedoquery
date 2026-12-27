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
package org.torpedoquery.core;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.query.GroupBy;
import org.torpedoquery.jpa.internal.query.OrderBy;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Mutable builder model representing a root entity or joined entity node in a
 * JPQL query tree.
 *
 * @param <T> the entity type
 */
public interface QueryBuilder<T> extends Serializable {

    String appendOrderBy(StringBuilder builder, AtomicInteger incrementor);

    String appendGroupBy(StringBuilder builder, AtomicInteger incrementor);

    StringBuilder appendWhereClause(StringBuilder builder, AtomicInteger incrementor);

    String getAlias(AtomicInteger incrementor);

    void addJoin(Join join);

    boolean hasSubJoin();

    String getJoins(AtomicInteger incrementor);

    default String getJoinsForCount(AtomicInteger incrementor) {
        return getJoins(incrementor);
    }

    void setWhereClause(ConditionBuilder<T> whereClause);

    List<ValueParameter<?>> getValueParameters();

    void setGroupBy(GroupBy groupBy);

    default boolean hasGroupBy() {
        return false;
    }

    void setWithClause(ConditionBuilder<T> withClause);

    boolean hasWithClause();

    String getWithClause(AtomicInteger incrementor);

    String getEntityName();

    default Class<?> getEntityClass() {
        return null;
    }

    void setOrderBy(OrderBy orderBy);

    default OrderBy getOrderBy() {
        return null;
    }

    Optional<OnGoingLogicalCondition> condition();

    default void resetAliasesAndParams() {
    }

    /**
     * Returns {@code true} if this query builder or any joined child has a
     * collection/map {@code fetch} join.
     *
     * @return {@code true} when a collection fetch join is present
     */
    default boolean hasCollectionFetchJoin() {
        return false;
    }

    /**
     * Returns {@code true} if this query builder or any joined child has a
     * collection/map join (fetch or non-fetch).
     *
     * @return {@code true} when a collection join is present
     */
    default boolean hasCollectionJoin() {
        return false;
    }

    /**
     * Returns {@code true} if this query builder or any joined child contains
     * an unescaped {@code LIKE}/{@code ILIKE} predicate.
     *
     * @return {@code true} when an unescaped like predicate is present
     */
    default boolean hasUnescapedLike() {
        return false;
    }

    /**
     * Returns the joins attached directly to this query builder.
     *
     * @return unmodifiable list of joins
     */
    default List<Join> getJoinList() {
        return List.of();
    }
}
