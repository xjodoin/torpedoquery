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

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.Function;
import org.torpedoquery.jpa.OnGoingCollectionCondition;
import org.torpedoquery.jpa.OnGoingComparableCondition;
import org.torpedoquery.jpa.OnGoingLikeCondition;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.OnGoingStringCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.conditions.LikeCondition.Type;
import org.torpedoquery.jpa.internal.selectors.NotSelector;
import org.torpedoquery.jpa.internal.selectors.SizeSelector;

public class ConditionBuilder<T> implements OnGoingComparableCondition<T>, OnGoingStringCondition<T>,
        OnGoingLikeCondition, OnGoingCollectionCondition<T>, Condition, Serializable {

    private static final long serialVersionUID = 1L;

    private Selector selector;
    private final LogicalCondition logicalCondition;
    private Condition condition;
    private boolean notLike;
    private boolean ignoreCase;
    private Character escapeChar;

    public ConditionBuilder(QueryBuilder<T> builder, Selector<?> selector) {
        this.logicalCondition = new LogicalCondition(builder, this);
        this.selector = selector;
    }

    public ConditionBuilder(LogicalCondition logicalCondition, Selector<?> selector) {
        this.logicalCondition = logicalCondition;
        this.selector = selector;
    }

    public LogicalCondition getLogicalCondition() {
        return logicalCondition;
    }

    public Selector<?> getSelector() {
        return selector;
    }

    public OnGoingLogicalCondition applyCondition(Condition replacement) {
        this.condition = replacement;
        return logicalCondition;
    }

    @Override
    public OnGoingLogicalCondition eq(T value) {
        return getOnGoingLogicalCondition(new EqualCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition eq(Class<? extends T> value) {
        return getOnGoingLogicalCondition(new EqualPolymorphicCondition<>(selector, value));
    }

    @Override
    public OnGoingLogicalCondition eqIgnoreCase(String value) {
        return getOnGoingLogicalCondition(new IgnoreCaseEqualCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition neq(T value) {
        return getOnGoingLogicalCondition(new NotEqualCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition neq(Class<? extends T> value) {
        return getOnGoingLogicalCondition(new NotEqualPolymorphicCondition<>(selector, value));
    }

    @Override
    public OnGoingLogicalCondition lt(T value) {
        return getOnGoingLogicalCondition(new LtCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition lte(T value) {
        return getOnGoingLogicalCondition(new LteCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition gt(T value) {
        return getOnGoingLogicalCondition(new GtCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition gte(T value) {
        return getOnGoingLogicalCondition(new GteCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition isNull() {
        return getOnGoingLogicalCondition(new IsNullCondition(selector));
    }

    @Override
    public OnGoingLogicalCondition isNotNull() {
        return getOnGoingLogicalCondition(new IsNotNullCondition(selector));
    }

    @Override
    public OnGoingLogicalCondition in(T... values) {
        return in(Arrays.asList(values));
    }

    @Override
    public OnGoingLogicalCondition in(Collection<T> values) {
        return getOnGoingLogicalCondition(new InCondition<>(selector, selector.generateParameter(values)));
    }

    @Override
    public OnGoingLogicalCondition in(Query<T> query) {
        return getOnGoingLogicalCondition(new InSubQueryCondition<>(selector, query));
    }

    @Override
    public OnGoingLogicalCondition notIn(T... values) {
        return notIn(Arrays.asList(values));
    }

    @Override
    public OnGoingLogicalCondition notIn(Collection<T> values) {
        return getOnGoingLogicalCondition(new NotInCondition<>(selector, selector.generateParameter(values)));
    }

    @Override
    public OnGoingLogicalCondition notIn(Query<T> subQuery) {
        return getOnGoingLogicalCondition(new NotInSubQueryCondition<>(selector, subQuery));
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return condition != null ? condition.createQueryFragment(incrementor) : "";
    }

    private OnGoingLogicalCondition getOnGoingLogicalCondition(Condition condition) {
        this.condition = condition;
        return logicalCondition;
    }

    @Override
    public List<Parameter> getParameters() {
        return condition != null ? condition.getParameters() : Collections.emptyList();
    }

    @Override
    public void resetAliasesAndParams() {
        if (condition != null) {
            condition.resetAliasesAndParams();
        }
        if (selector != null) {
            selector.resetAliasesAndParams();
        }
    }

    @Override
    public OnGoingLikeCondition like() {
        return this;
    }

    @Override
    public OnGoingLogicalCondition like(String likeValue) {
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.UNKNOW, likeValue));
    }

    @Override
    public OnGoingLikeCondition notLike() {
        notLike = true;
        return this;
    }

    @Override
    public OnGoingLogicalCondition notLike(String notLikeValue) {
        notLike = true;
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.UNKNOW, notLikeValue));
    }

    @Override
    public OnGoingLikeCondition ilike() {
        ignoreCase = true;
        return this;
    }

    @Override
    public OnGoingLogicalCondition ilike(String likeValue) {
        ignoreCase = true;
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.UNKNOW, likeValue));
    }

    @Override
    public OnGoingLikeCondition escape(char escapeChar) {
        this.escapeChar = escapeChar;
        return this;
    }

    private LikeCondition createLike(Type type, String toMatch) {
        Parameter param = selector.generateParameter(type.wrap(toMatch));
        if (notLike) {
            return new NotLikeCondition(selector, param, ignoreCase, escapeChar);
        }
        return new LikeCondition(selector, param, ignoreCase, escapeChar);
    }

    @Override
    public OnGoingLogicalCondition any(String toMatch) {
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.ANY, toMatch));
    }

    @Override
    public OnGoingLogicalCondition startsWith(String toMatch) {
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.STARTSWITH, toMatch));
    }

    @Override
    public OnGoingLogicalCondition endsWith(String toMatch) {
        return getOnGoingLogicalCondition(createLike(LikeCondition.Type.ENDSWITH, toMatch));
    }

    @Override
    public OnGoingLogicalCondition isEmpty() {
        return getOnGoingLogicalCondition(new IsEmptyCondition(selector));
    }

    @Override
    public OnGoingLogicalCondition isNotEmpty() {
        return getOnGoingLogicalCondition(new IsNotEmptyCondition(selector));
    }

    @Override
    public OnGoingLogicalCondition memberOf(T member) {
        return getOnGoingLogicalCondition(new MemberOfCondition<>(selector, selector.generateParameter(member)));
    }

    @Override
    @SuppressWarnings("unchecked")
    public OnGoingComparableCondition<Integer> size() {
        selector = new SizeSelector(selector);
        return (OnGoingComparableCondition<Integer>) this;
    }

    @Override
    public OnGoingLogicalCondition lt(ComparableFunction<T> value) {
        return getOnGoingLogicalCondition(new LtCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition lte(ComparableFunction<T> value) {
        return getOnGoingLogicalCondition(new LteCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition gt(ComparableFunction<T> value) {
        return getOnGoingLogicalCondition(new GtCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition gte(ComparableFunction<T> value) {
        return getOnGoingLogicalCondition(new GteCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition eq(Function<T> value) {
        return getOnGoingLogicalCondition(new EqualCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition neq(Function<T> value) {
        return getOnGoingLogicalCondition(new NotEqualCondition<>(selector, selector.generateParameter(value)));
    }

    @Override
    public OnGoingLogicalCondition between(T from, T to) {
        return getOnGoingLogicalCondition(new BetweenCondition<>(selector,
                Arrays.asList(selector.generateParameter(from), selector.generateParameter(to))));
    }

    @Override
    public OnGoingLogicalCondition notBetween(T from, T to) {
        return getOnGoingLogicalCondition(new BetweenCondition<>(new NotSelector(selector),
                Arrays.asList(selector.generateParameter(from), selector.generateParameter(to))));
    }

    @Override
    public OnGoingLogicalCondition between(ComparableFunction<T> from, ComparableFunction<T> to) {
        return getOnGoingLogicalCondition(new BetweenCondition<>(selector,
                Arrays.asList(selector.generateParameter(from), selector.generateParameter(to))));
    }

    @Override
    public OnGoingLogicalCondition notBetween(ComparableFunction<T> from, ComparableFunction<T> to) {
        return getOnGoingLogicalCondition(new BetweenCondition<>(new NotSelector(selector),
                Arrays.asList(selector.generateParameter(from), selector.generateParameter(to))));
    }

    @Override
    public <B> QueryBuilder<B> getBuilder() {
        return logicalCondition.getBuilder();
    }

    @Override
    public boolean hasUnescapedLike() {
        return condition != null && condition.hasUnescapedLike();
    }
}
