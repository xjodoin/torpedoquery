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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.Function;
import org.torpedoquery.jpa.OnGoingCollectionCondition;
import org.torpedoquery.jpa.OnGoingComparableCondition;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.OnGoingStringCondition;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.ValueOnGoingCondition;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;

/**
 * Placeholder logical condition that produces no SQL/JPQL until a real
 * condition is chained onto it.
 */
public class EmptyLogicalCondition implements OnGoingLogicalCondition, Condition {

    private static final long serialVersionUID = 1L;

    private Condition delegate;

    private <C> C capture(C condition) {
        if (condition instanceof ConditionBuilder<?> cb && cb.getLogicalCondition() != null) {
            this.delegate = cb.getLogicalCondition();
        } else if (condition instanceof Condition c) {
            this.delegate = c;
        }
        return condition;
    }

    @Override
    public <T> ValueOnGoingCondition<T> and(T property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> and(T property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <T> ValueOnGoingCondition<T> or(T property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> or(T property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> and(ComparableFunction<T> property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> or(ComparableFunction<T> property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public <T> OnGoingCollectionCondition<T> and(Collection<T> object) {
        return capture(Torpedo.condition(object));
    }

    @Override
    public <T> OnGoingCollectionCondition<T> or(Collection<T> object) {
        return capture(Torpedo.condition(object));
    }

    @Override
    public OnGoingStringCondition<String> and(String property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public OnGoingStringCondition<String> and(Function<String> function) {
        return capture(Torpedo.condition(function));
    }

    @Override
    public OnGoingStringCondition<String> or(String property) {
        return capture(Torpedo.condition(property));
    }

    @Override
    public OnGoingStringCondition<String> or(Function<String> function) {
        return capture(Torpedo.condition(function));
    }

    @Override
    public OnGoingLogicalCondition and(OnGoingLogicalCondition param) {
        return capture(Torpedo.condition(param));
    }

    @Override
    public OnGoingLogicalCondition or(OnGoingLogicalCondition param) {
        return capture(Torpedo.condition(param));
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return delegate != null ? delegate.createQueryFragment(incrementor) : "";
    }

    @Override
    public List<Parameter> getParameters() {
        return delegate != null ? delegate.getParameters() : Collections.emptyList();
    }

    @Override
    public <T> QueryBuilder<T> getBuilder() {
        return delegate != null ? delegate.getBuilder() : null;
    }
}
