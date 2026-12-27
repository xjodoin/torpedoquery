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
package org.torpedoquery.jpa.ref;

import java.util.Collection;
import java.util.function.Consumer;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.OnGoingLikeCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;

/**
 * Zero-proxy condition builder wrapping TorpedoQuery's native {@link ConditionBuilder} AST.
 *
 * @param <V> property value type
 */
public final class RefCondition<V> {

    private final ConditionBuilder<V> builder;
    private final Consumer<Condition> onApplied;
    private boolean applied;

    RefCondition(QueryBuilder<?> queryBuilder, RefPath<V> path, Consumer<Condition> onApplied) {
        this.builder = new ConditionBuilder<>((QueryBuilder<V>) queryBuilder, path.getSelector());
        this.onApplied = onApplied;
    }

    private void commit() {
        if (!applied) {
            applied = true;
            if (onApplied != null) {
                onApplied.accept(builder);
            }
        }
    }

    // ---- Equality & Nullability ----

    public RefCondition<V> eq(V value) {
        builder.eq(value);
        commit();
        return this;
    }

    public RefCondition<V> eq(RefPath<V> other) {
        builder.eq(other);
        commit();
        return this;
    }

    public RefCondition<V> eqIgnoreCase(String value) {
        builder.eqIgnoreCase(value);
        commit();
        return this;
    }

    public RefCondition<V> neq(V value) {
        builder.neq(value);
        commit();
        return this;
    }

    public RefCondition<V> neq(RefPath<V> other) {
        builder.neq(other);
        commit();
        return this;
    }

    public RefCondition<V> isNull() {
        builder.isNull();
        commit();
        return this;
    }

    public RefCondition<V> isNotNull() {
        builder.isNotNull();
        commit();
        return this;
    }

    // ---- Comparisons & Ranges ----

    public RefCondition<V> lt(V value) {
        builder.lt(value);
        commit();
        return this;
    }

    public RefCondition<V> lt(ComparableFunction<V> other) {
        builder.lt(other);
        commit();
        return this;
    }

    public RefCondition<V> lte(V value) {
        builder.lte(value);
        commit();
        return this;
    }

    public RefCondition<V> lte(ComparableFunction<V> other) {
        builder.lte(other);
        commit();
        return this;
    }

    public RefCondition<V> gt(V value) {
        builder.gt(value);
        commit();
        return this;
    }

    public RefCondition<V> gt(ComparableFunction<V> other) {
        builder.gt(other);
        commit();
        return this;
    }

    public RefCondition<V> gte(V value) {
        builder.gte(value);
        commit();
        return this;
    }

    public RefCondition<V> gte(ComparableFunction<V> other) {
        builder.gte(other);
        commit();
        return this;
    }

    public RefCondition<V> between(V from, V to) {
        builder.between(from, to);
        commit();
        return this;
    }

    public RefCondition<V> notBetween(V from, V to) {
        builder.notBetween(from, to);
        commit();
        return this;
    }

    // ---- Set Membership ----

    @SafeVarargs
    public final RefCondition<V> in(V... values) {
        builder.in(values);
        commit();
        return this;
    }

    public RefCondition<V> in(Collection<V> values) {
        builder.in(values);
        commit();
        return this;
    }

    public RefCondition<V> in(Query<V> subQuery) {
        builder.in(subQuery);
        commit();
        return this;
    }

    @SafeVarargs
    public final RefCondition<V> notIn(V... values) {
        builder.notIn(values);
        commit();
        return this;
    }

    public RefCondition<V> notIn(Collection<V> values) {
        builder.notIn(values);
        commit();
        return this;
    }

    public RefCondition<V> notIn(Query<V> subQuery) {
        builder.notIn(subQuery);
        commit();
        return this;
    }

    // ---- LIKE / ILIKE ----

    public RefLikeCondition like() {
        return new RefLikeCondition(builder.like(), this::commit);
    }

    public RefCondition<V> like(String pattern) {
        builder.like(pattern);
        commit();
        return this;
    }

    public RefLikeCondition notLike() {
        return new RefLikeCondition(builder.notLike(), this::commit);
    }

    public RefCondition<V> notLike(String pattern) {
        builder.notLike(pattern);
        commit();
        return this;
    }

    public RefLikeCondition ilike() {
        return new RefLikeCondition(builder.ilike(), this::commit);
    }

    public RefCondition<V> ilike(String pattern) {
        builder.ilike(pattern);
        commit();
        return this;
    }

    // ---- Collection predicates ----

    public RefCondition<V> isEmpty() {
        builder.isEmpty();
        commit();
        return this;
    }

    public RefCondition<V> isNotEmpty() {
        builder.isNotEmpty();
        commit();
        return this;
    }

    public RefCondition<V> memberOf(V element) {
        builder.memberOf(element);
        commit();
        return this;
    }

    @SuppressWarnings("unchecked")
    public RefCondition<Integer> size() {
        builder.size();
        commit();
        return (RefCondition<Integer>) this;
    }

    public ConditionBuilder<V> getConditionBuilder() {
        return builder;
    }

    /**
     * Sub-builder for {@code like()}, {@code notLike()}, and {@code ilike()}
     * predicates, including wildcard-safe {@code *Escaped} variants.
     */
    public static final class RefLikeCondition {
        private final OnGoingLikeCondition delegate;
        private final Runnable onCommit;

        RefLikeCondition(OnGoingLikeCondition delegate, Runnable onCommit) {
            this.delegate = delegate;
            this.onCommit = onCommit;
        }

        public RefLikeCondition escape(char escapeChar) {
            delegate.escape(escapeChar);
            return this;
        }

        public void any(String toMatch) {
            delegate.any(toMatch);
            onCommit.run();
        }

        public void anyEscaped(String toMatch) {
            delegate.anyEscaped(toMatch);
            onCommit.run();
        }

        public void startsWith(String toMatch) {
            delegate.startsWith(toMatch);
            onCommit.run();
        }

        public void startsWithEscaped(String toMatch) {
            delegate.startsWithEscaped(toMatch);
            onCommit.run();
        }

        public void endsWith(String toMatch) {
            delegate.endsWith(toMatch);
            onCommit.run();
        }

        public void endsWithEscaped(String toMatch) {
            delegate.endsWithEscaped(toMatch);
            onCommit.run();
        }
    }
}
