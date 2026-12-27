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
package org.torpedoquery.jpa.internal.query;

import static org.torpedoquery.jpa.internal.conditions.ConditionHelper.getConditionClause;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.conditions.AndCondition;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.conditions.LogicalCondition;
import org.torpedoquery.jpa.internal.utils.EntityNameResolver;

/**
 * Default {@link QueryBuilder} storing joins, {@code where}/{@code on},
 * {@code group by}, and {@code order by} clauses for an entity node.
 *
 * @param <T> the entity type
 */
public class DefaultQueryBuilder<T> implements QueryBuilder<T> {

    private static final long serialVersionUID = 1L;

    private final Class<?> toQuery;
    private final List<Join> joins = new ArrayList<>();
    private ConditionBuilder<T> whereClause;
    private ConditionBuilder<T> withClause;

    private String alias;
    private OrderBy orderBy;
    private GroupBy groupBy;

    public DefaultQueryBuilder(Class<?> toQuery) {
        this.toQuery = toQuery;
    }

    @Override
    public String getEntityName() {
        return EntityNameResolver.getEntityName(toQuery);
    }

    @Override
    public Class<?> getEntityClass() {
        return toQuery;
    }

    @Override
    public String appendOrderBy(StringBuilder builder, AtomicInteger incrementor) {
        if (orderBy != null) {
            orderBy.createQueryFragment(builder, this, incrementor);
        }
        return builder.toString();
    }

    @Override
    public String appendGroupBy(StringBuilder builder, AtomicInteger incrementor) {
        if (groupBy != null) {
            groupBy.createQueryFragment(builder, incrementor);
        }
        for (Join join : joins) {
            join.appendGroupBy(builder, incrementor);
        }
        return builder.toString();
    }

    @Override
    public StringBuilder appendWhereClause(StringBuilder builder, AtomicInteger incrementor) {
        Condition whereClauseCondition = getConditionClause(whereClause);
        if (whereClauseCondition != null) {
            String fragment = whereClauseCondition.createQueryFragment(incrementor);
            if (fragment != null && !fragment.isEmpty()) {
                if (builder.length() == 0) {
                    builder.append(" where ").append(fragment).append(' ');
                } else {
                    builder.append("and ").append(fragment).append(' ');
                }
            }
        }
        for (Join join : joins) {
            join.appendWhereClause(builder, incrementor);
        }
        return builder;
    }

    @Override
    public String getAlias(AtomicInteger incrementor) {
        if (alias == null) {
            final char[] charArray = getEntityName().toCharArray();
            charArray[0] = Character.toLowerCase(charArray[0]);
            alias = new String(charArray) + "_" + incrementor.getAndIncrement();
        }
        return alias;
    }

    @Override
    public void addJoin(Join join) {
        joins.add(join);
    }

    @Override
    public boolean hasSubJoin() {
        return !joins.isEmpty();
    }

    @Override
    public String getJoins(AtomicInteger incrementor) {
        StringBuilder builder = new StringBuilder();
        String parentAlias = getAlias(incrementor);
        for (Join join : joins) {
            builder.append(join.getJoin(parentAlias, incrementor));
        }
        return builder.toString();
    }

    @Override
    public String getJoinsForCount(AtomicInteger incrementor) {
        StringBuilder builder = new StringBuilder();
        String parentAlias = getAlias(incrementor);
        for (Join join : joins) {
            builder.append(join.getJoinForCount(parentAlias, incrementor));
        }
        return builder.toString();
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void setWhereClause(ConditionBuilder<T> newWhereClause) {
        if (this.whereClause == null) {
            this.whereClause = newWhereClause;
        } else {
            Condition existing = getConditionClause(this.whereClause);
            Condition added = getConditionClause(newWhereClause);
            LogicalCondition combined = new LogicalCondition<>(this, new AndCondition(existing, added));
            this.whereClause = new ConditionBuilder<>(combined, null);
        }
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> valueParameters = new ArrayList<>();

        feedValueParameters(valueParameters, getConditionClause(whereClause));
        feedValueParameters(valueParameters, getConditionClause(withClause));

        for (Join join : joins) {
            valueParameters.addAll(join.getParams());
        }

        if (groupBy != null) {
            feedValueParameters(valueParameters, groupBy.getCondition());
            valueParameters.addAll(groupBy.getValueParameters());
        }

        if (orderBy != null) {
            valueParameters.addAll(orderBy.getValueParameters());
        }

        return valueParameters;
    }

    private static void feedValueParameters(List<ValueParameter<?>> valueParameters, Condition clauseCondition) {
        if (clauseCondition != null) {
            valueParameters.addAll(clauseCondition.getValueParameters());
        }
    }

    @Override
    public void setOrderBy(OrderBy orderBy) {
        this.orderBy = orderBy;
    }

    @Override
    public OrderBy getOrderBy() {
        return orderBy;
    }

    @Override
    public void setGroupBy(GroupBy groupBy) {
        this.groupBy = groupBy;
    }

    @Override
    public boolean hasGroupBy() {
        return groupBy != null && !groupBy.isEmpty();
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void setWithClause(ConditionBuilder<T> newWithClause) {
        if (this.withClause == null) {
            this.withClause = newWithClause;
        } else {
            Condition existing = getConditionClause(this.withClause);
            Condition added = getConditionClause(newWithClause);
            LogicalCondition combined = new LogicalCondition<>(this, new AndCondition(existing, added));
            this.withClause = new ConditionBuilder<>(combined, null);
        }
    }

    @Override
    public boolean hasWithClause() {
        return withClause != null;
    }

    @Override
    public String getWithClause(AtomicInteger incrementor) {
        StringBuilder builder = new StringBuilder();
        Condition with = getConditionClause(withClause);
        if (with != null) {
            String fragment = with.createQueryFragment(incrementor);
            if (fragment != null && !fragment.isEmpty()) {
                builder.append(" on ").append(fragment).append(' ');
            }
        }
        return builder.toString();
    }

    @Override
    public boolean hasCollectionFetchJoin() {
        for (Join join : joins) {
            if (join.isCollectionFetch()) {
                return true;
            }
            QueryBuilder<?> child = join.getJoinedBuilder();
            if (child != null && child.hasCollectionFetchJoin()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasCollectionJoin() {
        for (Join join : joins) {
            if (join.isCollectionJoin()) {
                return true;
            }
            QueryBuilder<?> child = join.getJoinedBuilder();
            if (child != null && child.hasCollectionJoin()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasUnescapedLike() {
        Condition where = getConditionClause(whereClause);
        if (where != null && where.hasUnescapedLike()) {
            return true;
        }
        Condition with = getConditionClause(withClause);
        if (with != null && with.hasUnescapedLike()) {
            return true;
        }
        for (Join join : joins) {
            if (join.hasUnescapedLike()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<Join> getJoinList() {
        return Collections.unmodifiableList(joins);
    }

    @Override
    public Optional<OnGoingLogicalCondition> condition() {
        return Optional.ofNullable(Optional.ofNullable(whereClause).orElse(withClause))
                .map(ConditionBuilder::getLogicalCondition);
    }

    @Override
    public void resetAliasesAndParams() {
        this.alias = null;
        resetConditionParams(getConditionClause(whereClause));
        resetConditionParams(getConditionClause(withClause));
        for (Join join : joins) {
            join.resetAliasesAndParams();
        }
        if (groupBy != null) {
            resetConditionParams(groupBy.getCondition());
            groupBy.resetAliasesAndParams();
        }
        if (orderBy != null) {
            orderBy.resetAliasesAndParams();
        }
    }

    private static void resetConditionParams(Condition condition) {
        if (condition != null) {
            condition.resetAliasesAndParams();
        }
    }
}
