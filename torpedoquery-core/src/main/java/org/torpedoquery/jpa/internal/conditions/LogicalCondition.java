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
package org.torpedoquery.jpa.internal.conditions;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.Function;
import org.torpedoquery.jpa.OnGoingCollectionCondition;
import org.torpedoquery.jpa.OnGoingComparableCondition;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.OnGoingStringCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.ValueOnGoingCondition;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;

public class LogicalCondition<E> implements OnGoingLogicalCondition, Condition {

    private static final long serialVersionUID = 1L;

    private Condition condition;
    private final QueryBuilder<E> builder;

    public LogicalCondition(QueryBuilder<E> builder, Condition condition) {
        this.builder = builder;
        this.condition = condition;
    }

    @Override
    public <T1> ValueOnGoingCondition<T1> and(T1 property) {
        ValueOnGoingCondition<T1> right = ConditionHelper.createCondition(this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public <T1> ValueOnGoingCondition<T1> or(T1 property) {
        ValueOnGoingCondition<T1> right = ConditionHelper.createCondition(this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> and(T property) {
        OnGoingComparableCondition<V> right = ConditionHelper.createCondition(this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> or(T property) {
        OnGoingComparableCondition<V> right = ConditionHelper.createCondition(this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public List<Parameter> getParameters() {
        return condition.getParameters();
    }

    @Override
    public void resetAliasesAndParams() {
        condition.resetAliasesAndParams();
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return condition.createQueryFragment(incrementor);
    }

    @Override
    public OnGoingLogicalCondition and(OnGoingLogicalCondition other) {
        this.condition = new AndCondition(this.condition, new GroupingCondition((Condition) other));
        return this;
    }

    @Override
    public OnGoingLogicalCondition or(OnGoingLogicalCondition other) {
        this.condition = new OrCondition(this.condition, new GroupingCondition((Condition) other));
        return this;
    }

    @Override
    public OnGoingLogicalCondition andExists(Query<?> subQuery) {
        this.condition = new AndCondition(this.condition, new ExistsCondition(subQuery, false));
        return this;
    }

    @Override
    public OnGoingLogicalCondition orExists(Query<?> subQuery) {
        this.condition = new OrCondition(this.condition, new ExistsCondition(subQuery, false));
        return this;
    }

    @Override
    public OnGoingLogicalCondition andNotExists(Query<?> subQuery) {
        this.condition = new AndCondition(this.condition, new ExistsCondition(subQuery, true));
        return this;
    }

    @Override
    public OnGoingLogicalCondition orNotExists(Query<?> subQuery) {
        this.condition = new OrCondition(this.condition, new ExistsCondition(subQuery, true));
        return this;
    }

    @Override
    public OnGoingStringCondition<String> and(String property) {
        OnGoingStringCondition<String> right = ConditionHelper.createCondition(this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public OnGoingStringCondition<String> and(Function<String> function) {
        OnGoingStringCondition<String> right = ConditionHelper.createCondition(function, this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public OnGoingStringCondition<String> or(String property) {
        OnGoingStringCondition<String> right = ConditionHelper.createCondition(this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public OnGoingStringCondition<String> or(Function<String> function) {
        OnGoingStringCondition<String> right = ConditionHelper.createCondition(function, this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public <T1> OnGoingCollectionCondition<T1> and(Collection<T1> object) {
        OnGoingCollectionCondition<T1> right = ConditionHelper.createCondition(this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public <T1> OnGoingCollectionCondition<T1> or(Collection<T1> object) {
        OnGoingCollectionCondition<T1> right = ConditionHelper.createCondition(this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> and(ComparableFunction<T> function) {
        OnGoingComparableCondition<V> right = (OnGoingComparableCondition<V>) ConditionHelper.createCondition(function, this);
        condition = new AndCondition(condition, (Condition) right);
        return right;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> or(ComparableFunction<T> function) {
        OnGoingComparableCondition<V> right = (OnGoingComparableCondition<V>) ConditionHelper.createCondition(function, this);
        condition = new OrCondition(condition, (Condition) right);
        return right;
    }

    @Override
    public QueryBuilder<E> getBuilder() {
        return builder;
    }

    @Override
    public boolean hasUnescapedLike() {
        return condition != null && condition.hasUnescapedLike();
    }
}
