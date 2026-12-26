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

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.utils.EntityNameResolver;

/**
 * Wraps a base {@link QueryBuilder} to emit standard JPA 3.2
 * {@code treat(alias as SubclassEntityName)} expressions while delegating
 * joins, conditions, and parameters to the underlying entity builder.
 *
 * @param <T> the subtype being treated
 */
public class TreatedQueryBuilder<T> implements QueryBuilder<T> {

    private static final long serialVersionUID = 1L;

    @SuppressWarnings("rawtypes")
    private final QueryBuilder delegate;
    private final Class<T> subclass;

    public TreatedQueryBuilder(QueryBuilder<?> delegate, Class<T> subclass) {
        this.delegate = delegate;
        this.subclass = subclass;
    }

    @Override
    public String getAlias(AtomicInteger incrementor) {
        return "treat(" + delegate.getAlias(incrementor) + " as " + EntityNameResolver.getEntityName(subclass) + ")";
    }

    @Override
    public String appendOrderBy(StringBuilder builder, AtomicInteger incrementor) {
        return delegate.appendOrderBy(builder, incrementor);
    }

    @Override
    public String appendGroupBy(StringBuilder builder, AtomicInteger incrementor) {
        return delegate.appendGroupBy(builder, incrementor);
    }

    @Override
    public StringBuilder appendWhereClause(StringBuilder builder, AtomicInteger incrementor) {
        return delegate.appendWhereClause(builder, incrementor);
    }

    @Override
    public void addJoin(Join join) {
        delegate.addJoin(join);
    }

    @Override
    public boolean hasSubJoin() {
        return delegate.hasSubJoin();
    }

    @Override
    public String getJoins(AtomicInteger incrementor) {
        return delegate.getJoins(incrementor);
    }

    @Override
    public String getJoinsForCount(AtomicInteger incrementor) {
        return delegate.getJoinsForCount(incrementor);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void setWhereClause(ConditionBuilder<T> whereClause) {
        delegate.setWhereClause(whereClause);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<ValueParameter<?>> getValueParameters() {
        return delegate.getValueParameters();
    }

    @Override
    public void setGroupBy(GroupBy groupBy) {
        delegate.setGroupBy(groupBy);
    }

    @Override
    public boolean hasGroupBy() {
        return delegate.hasGroupBy();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void setWithClause(ConditionBuilder<T> withClause) {
        delegate.setWithClause(withClause);
    }

    @Override
    public boolean hasWithClause() {
        return delegate.hasWithClause();
    }

    @Override
    public String getWithClause(AtomicInteger incrementor) {
        return delegate.getWithClause(incrementor);
    }

    @Override
    public String getEntityName() {
        return EntityNameResolver.getEntityName(subclass);
    }

    @Override
    public Class<?> getEntityClass() {
        return subclass;
    }

    @Override
    public void setOrderBy(OrderBy orderBy) {
        delegate.setOrderBy(orderBy);
    }

    @Override
    public OrderBy getOrderBy() {
        return delegate.getOrderBy();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<OnGoingLogicalCondition> condition() {
        return delegate.condition();
    }

    @Override
    public void resetAliasesAndParams() {
        delegate.resetAliasesAndParams();
    }
}
