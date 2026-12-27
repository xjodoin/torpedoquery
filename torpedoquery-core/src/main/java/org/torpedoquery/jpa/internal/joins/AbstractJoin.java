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
package org.torpedoquery.jpa.internal.joins;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.conditions.LogicalCondition;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Base class for JPQL join clauses ({@code inner}, {@code left}, {@code right},
 * and {@code fetch} variants).
 */
public abstract class AbstractJoin implements Join {

    private final QueryBuilder<?> join;
    private String fieldName;
    private LogicalCondition joinCondition;
    private final boolean fetch;
    private final boolean collectionJoin;

    /**
     * Creates an association join.
     *
     * @param join      the joined entity query builder
     * @param fieldName the association attribute name on the parent entity
     */
    protected AbstractJoin(QueryBuilder<?> join, String fieldName) {
        this(join, fieldName, false, false);
    }

    /**
     * Creates an association join, optionally marked as {@code fetch}.
     *
     * @param join      the joined entity query builder
     * @param fieldName the association attribute name on the parent entity
     * @param fetch     {@code true} to emit {@code join fetch}
     */
    protected AbstractJoin(QueryBuilder<?> join, String fieldName, boolean fetch) {
        this(join, fieldName, fetch, false);
    }

    /**
     * Creates an association join with explicit {@code fetch} and collection flags.
     *
     * @param join           the joined entity query builder
     * @param fieldName      the association attribute name on the parent entity
     * @param fetch          {@code true} to emit {@code join fetch}
     * @param collectionJoin {@code true} when joining a collection or map association
     */
    protected AbstractJoin(QueryBuilder<?> join, String fieldName, boolean fetch, boolean collectionJoin) {
        this.join = join;
        this.fieldName = fieldName;
        this.fetch = fetch;
        this.collectionJoin = collectionJoin;
    }

    /**
     * Creates an ad-hoc entity join with an explicit {@code on} condition.
     *
     * @param join          the joined entity query builder
     * @param joinCondition the join predicate
     */
    protected AbstractJoin(QueryBuilder<?> join, LogicalCondition joinCondition) {
        this.join = join;
        this.joinCondition = joinCondition;
        this.fetch = false;
        this.collectionJoin = false;
    }

    @Override
    public String getJoin(String parentAlias, AtomicInteger incrementor) {
        return renderJoin(parentAlias, incrementor, fetch);
    }

    @Override
    public String getJoinForCount(String parentAlias, AtomicInteger incrementor) {
        return renderJoin(parentAlias, incrementor, false);
    }

    private String renderJoin(String parentAlias, AtomicInteger incrementor, boolean includeFetch) {
        if (includeFetch && !join.hasWithClause() && !join.hasSubJoin()) {
            return " " + getJoinType() + " join fetch " + parentAlias + "." + fieldName;
        }
        String fetchKeyword = includeFetch ? " fetch" : "";
        if (joinCondition != null) {
            return " " + getJoinType() + " join" + fetchKeyword + " " + join.getEntityName() + " "
                    + join.getAlias(incrementor) + " on " + joinCondition.createQueryFragment(incrementor);
        }
        return (" " + getJoinType() + " join" + fetchKeyword + " " + parentAlias + "." + fieldName + " "
                + join.getAlias(incrementor))
                + (join.hasWithClause() ? join.getWithClause(incrementor) : "")
                + (join.hasSubJoin() ? (includeFetch ? join.getJoins(incrementor) : join.getJoinsForCount(incrementor)) : "");
    }

    @Override
    public void appendWhereClause(StringBuilder builder, AtomicInteger incrementor) {
        join.appendWhereClause(builder, incrementor);
    }

    @Override
    public void appendGroupBy(StringBuilder builder, AtomicInteger incrementor) {
        join.appendGroupBy(builder, incrementor);
    }

    @Override
    public List<ValueParameter<?>> getParams() {
        List<ValueParameter<?>> valueParameters = join.getValueParameters();
        if (joinCondition != null) {
            valueParameters.addAll(joinCondition.getValueParameters());
        }
        return valueParameters;
    }

    @Override
    public void resetAliasesAndParams() {
        join.resetAliasesAndParams();
        if (joinCondition != null) {
            joinCondition.resetAliasesAndParams();
        }
    }

    /**
     * Returns whether this join uses the {@code fetch} keyword.
     *
     * @return {@code true} for fetch joins
     */
    @Override
    public boolean isFetch() {
        return fetch;
    }

    @Override
    public boolean isCollectionJoin() {
        return collectionJoin;
    }

    @Override
    public QueryBuilder<?> getJoinedBuilder() {
        return join;
    }

    @Override
    public boolean hasUnescapedLike() {
        return join.hasUnescapedLike() || (joinCondition != null && joinCondition.hasUnescapedLike());
    }

    /**
     * Returns the JPQL join keyword ({@code inner}, {@code left}, or {@code right}).
     *
     * @return the join type keyword
     */
    public abstract String getJoinType();
}
