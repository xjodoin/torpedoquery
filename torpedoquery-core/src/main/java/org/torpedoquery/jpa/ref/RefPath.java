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

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.SerializableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.SelectorParameter;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.selectors.PropertySelector;

/**
 * Zero-proxy typed property or JPQL expression reference used by {@link RefQuery}
 * and the Kotlin DSL. Safe for {@code final} classes, Java {@code record}s, and
 * GraalVM Native Image builds.
 *
 * @param <V> value type of the property or expression
 */
public class RefPath<V> implements Selector<V>, ComparableFunction<V>, Serializable {

    private static final long serialVersionUID = 1L;

    private final QueryBuilder<?> queryBuilder;
    private final String propertyPath;
    private final Selector<V> selector;

    RefPath(QueryBuilder<?> queryBuilder, String propertyPath, Selector<V> selector) {
        this.queryBuilder = queryBuilder;
        this.propertyPath = propertyPath;
        this.selector = selector;
    }

    static <V> RefPath<V> property(QueryBuilder<?> queryBuilder, String propertyPath) {
        return new RefPath<>(queryBuilder, propertyPath, new PropertySelector<>(queryBuilder, propertyPath));
    }

    static <V> RefPath<V> expression(QueryBuilder<?> queryBuilder, Selector<V> selector) {
        return new RefPath<>(queryBuilder, null, selector);
    }

    /**
     * Navigates a nested attribute (for {@code @Embeddable}, Java {@code record}s,
     * or single-valued associations) without creating a proxy or explicit join.
     *
     * @param getter next attribute method reference
     * @param <N>    nested attribute type
     * @return chained path
     */
    public <N> RefPath<N> then(SerializableFunction<V, N> getter) {
        return then(getter.resolvePropertyName());
    }

    /**
     * Navigates a nested attribute by name without creating a proxy or explicit join.
     *
     * @param nextProperty nested attribute name
     * @param <N>          nested attribute type
     * @return chained path
     */
    public <N> RefPath<N> then(String nextProperty) {
        if (propertyPath == null || queryBuilder == null) {
            throw new IllegalStateException("Cannot chain property '" + nextProperty + "' on a computed expression path");
        }
        return RefPath.property(queryBuilder, propertyPath + "." + nextProperty);
    }

    public String getPropertyPath() {
        return propertyPath;
    }

    public QueryBuilder<?> getQueryBuilder() {
        return queryBuilder;
    }

    Selector<V> getSelector() {
        return selector;
    }

    // ---- Scalar & Aggregate JPQL Functions ----

    public RefPath<String> lower() {
        return wrapFunction("lower", String.class);
    }

    public RefPath<String> upper() {
        return wrapFunction("upper", String.class);
    }

    public RefPath<String> trim() {
        return wrapFunction("trim", String.class);
    }

    public RefPath<Integer> length() {
        return wrapFunction("length", Integer.class);
    }

    public RefPath<Long> count() {
        return wrapFunction("count", Long.class);
    }

    public RefPath<Long> countDistinct() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "count(distinct " + s + ")", "count"));
    }

    public RefPath<V> distinct() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "distinct " + s, "distinct"));
    }

    public RefPath<V> min() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "min(" + s + ")", "min"));
    }

    public RefPath<V> max() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "max(" + s + ")", "max"));
    }

    public RefPath<Double> avg() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "avg(" + s + ")", "avg"));
    }

    public RefPath<V> sum() {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> "sum(" + s + ")", "sum"));
    }

    public RefPath<V> coalesce(V fallback) {
        ValueParameter<V> param = new ValueParameter<>("coalesce", fallback);
        return RefPath.expression(queryBuilder, new CoalesceSelector<>(selector, param));
    }

    // ---- Order builders ----

    public RefOrder asc() {
        return new RefOrder(this, true, RefOrder.NullsOrder.DEFAULT);
    }

    public RefOrder desc() {
        return new RefOrder(this, false, RefOrder.NullsOrder.DEFAULT);
    }

    private <R> RefPath<R> wrapFunction(String fn, Class<R> ignored) {
        return RefPath.expression(queryBuilder, new WrappedSelector<>(selector, s -> fn + "(" + s + ")", fn));
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return selector.createQueryFragment(incrementor);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Parameter<V> generateParameter(V value) {
        if (value instanceof Selector<?> sel) {
            return (Parameter<V>) new SelectorParameter<>(sel);
        }
        return selector.generateParameter(value);
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        return selector.getValueParameters();
    }

    @Override
    public void resetAliasesAndParams() {
        selector.resetAliasesAndParams();
    }

    @Override
    public Object getProxy() {
        return null;
    }

    private static final class WrappedSelector<R> implements Selector<R> {
        private static final long serialVersionUID = 1L;
        private final Selector<?> delegate;
        private final java.io.Serializable formatter;
        private final String paramName;

        WrappedSelector(Selector<?> delegate, SerializableFunction<String, String> formatter, String paramName) {
            this.delegate = delegate;
            this.formatter = formatter;
            this.paramName = paramName;
        }

        @Override
        @SuppressWarnings("unchecked")
        public String createQueryFragment(AtomicInteger incrementor) {
            return ((SerializableFunction<String, String>) formatter).apply(delegate.createQueryFragment(incrementor));
        }

        @Override
        @SuppressWarnings("unchecked")
        public Parameter<R> generateParameter(R value) {
            if (value instanceof Selector<?> sel) {
                return (Parameter<R>) new SelectorParameter<>(sel);
            }
            return new ValueParameter<>(paramName, value);
        }

        @Override
        public List<ValueParameter<?>> getValueParameters() {
            return delegate.getValueParameters();
        }

        @Override
        public void resetAliasesAndParams() {
            delegate.resetAliasesAndParams();
        }
    }

    private static final class CoalesceSelector<R> implements Selector<R> {
        private static final long serialVersionUID = 1L;
        private final Selector<?> delegate;
        private final ValueParameter<R> fallbackParam;

        CoalesceSelector(Selector<?> delegate, ValueParameter<R> fallbackParam) {
            this.delegate = delegate;
            this.fallbackParam = fallbackParam;
        }

        @Override
        public String createQueryFragment(AtomicInteger incrementor) {
            return "coalesce(" + delegate.createQueryFragment(incrementor) + ", " + fallbackParam.generate(incrementor) + ")";
        }

        @Override
        @SuppressWarnings("unchecked")
        public Parameter<R> generateParameter(R value) {
            if (value instanceof Selector<?> sel) {
                return (Parameter<R>) new SelectorParameter<>(sel);
            }
            return new ValueParameter<>("coalesce", value);
        }

        @Override
        public List<ValueParameter<?>> getValueParameters() {
            List<ValueParameter<?>> params = new ArrayList<>(delegate.getValueParameters());
            params.add(fallbackParam);
            return params;
        }

        @Override
        public void resetAliasesAndParams() {
            delegate.resetAliasesAndParams();
            fallbackParam.resetName();
        }
    }
}
