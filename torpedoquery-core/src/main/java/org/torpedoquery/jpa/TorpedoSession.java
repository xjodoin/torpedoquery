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

import java.util.Collection;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;

/**
 * Scoped, leak-free query building session implementing {@link AutoCloseable}.
 * Using {@code Torpedo.session()} or {@code Torpedo.query(...)} isolates query
 * state safely across virtual threads, thread pools, and nested helper methods,
 * restoring any enclosing context on {@link #close()}.
 */
public class TorpedoSession implements AutoCloseable {

    private final TorpedoProxy previousProxy;
    private TorpedoProxy currentProxy;
    private boolean closed;

    public TorpedoSession() {
        this.previousProxy = TorpedoMagic.getQuery();
        TorpedoMagic.enterSession();
        TorpedoMagic.setQuery(null);
    }

    private void activate() {
        if (closed) {
            throw new IllegalStateException("TorpedoSession is already closed");
        }
        if (currentProxy != null) {
            TorpedoMagic.setQuery(currentProxy);
        }
    }

    public <T> T from(Class<T> entityClass) {
        T proxy = Torpedo.from(entityClass);
        this.currentProxy = (TorpedoProxy) proxy;
        return proxy;
    }

    public <T, E extends T> E treat(T toTreat, Class<E> subclass) {
        activate();
        return Torpedo.treat(toTreat, subclass);
    }

    public <T> Query<T> select(T value) {
        activate();
        return Torpedo.select(value);
    }

    public <T> Query<T> select(Function<T> value) {
        activate();
        return Torpedo.select(value);
    }

    public Query<Object[]> select(Object... values) {
        activate();
        return Torpedo.select(values);
    }

    public <R> Query<R> selectNew(Class<R> dtoClass, Object... values) {
        activate();
        return Torpedo.selectNew(dtoClass, values);
    }

    public <T> T innerJoin(T toJoin) {
        activate();
        return Torpedo.innerJoin(toJoin);
    }

    public <T> T innerJoin(Collection<T> toJoin) {
        activate();
        return Torpedo.innerJoin(toJoin);
    }

    public <T> T innerJoin(Map<?, T> toJoin) {
        activate();
        return Torpedo.innerJoin(toJoin);
    }

    public <T> T innerJoinFetch(T toJoin) {
        activate();
        return Torpedo.innerJoinFetch(toJoin);
    }

    public <T> T innerJoinFetch(Collection<T> toJoin) {
        activate();
        return Torpedo.innerJoinFetch(toJoin);
    }

    public <T> T leftJoin(T toJoin) {
        activate();
        return Torpedo.leftJoin(toJoin);
    }

    public <T> T leftJoin(Collection<T> toJoin) {
        activate();
        return Torpedo.leftJoin(toJoin);
    }

    public <T> T leftJoin(Map<?, T> toJoin) {
        activate();
        return Torpedo.leftJoin(toJoin);
    }

    public <T> T leftJoinFetch(T toJoin) {
        activate();
        return Torpedo.leftJoinFetch(toJoin);
    }

    public <T> T leftJoinFetch(Collection<T> toJoin) {
        activate();
        return Torpedo.leftJoinFetch(toJoin);
    }

    public <T> T rightJoin(T toJoin) {
        activate();
        return Torpedo.rightJoin(toJoin);
    }

    public <T> T rightJoinFetch(T toJoin) {
        activate();
        return Torpedo.rightJoinFetch(toJoin);
    }

    public <T> ValueOnGoingCondition<T> where(T object) {
        activate();
        return Torpedo.where(object);
    }

    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> where(T object) {
        activate();
        return Torpedo.where(object);
    }

    public OnGoingStringCondition<String> where(String object) {
        activate();
        return Torpedo.where(object);
    }

    public OnGoingStringCondition<String> where(Function<String> function) {
        activate();
        return Torpedo.where(function);
    }

    public <T> OnGoingCollectionCondition<T> where(Collection<T> object) {
        activate();
        return Torpedo.where(object);
    }

    public <T> OnGoingComparableCondition<T> where(ComparableFunction<T> object) {
        activate();
        return Torpedo.where(object);
    }

    public OnGoingLogicalCondition where(OnGoingLogicalCondition condition) {
        activate();
        return Torpedo.where(condition);
    }

    public <T> OnGoingLogicalCondition condition(OnGoingLogicalCondition condition) {
        activate();
        return Torpedo.condition(condition);
    }

    public <T> ValueOnGoingCondition<T> condition(T object) {
        activate();
        return Torpedo.condition(object);
    }

    public OnGoingStringCondition<String> condition(String object) {
        activate();
        return Torpedo.condition(object);
    }

    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> condition(T object) {
        activate();
        return Torpedo.condition(object);
    }

    public <V, T extends Comparable<V>> OnGoingComparableCondition<V> condition(ComparableFunction<T> function) {
        activate();
        return Torpedo.condition(function);
    }

    public OnGoingStringCondition<String> condition(Function<String> function) {
        activate();
        return Torpedo.condition(function);
    }

    public <T> OnGoingCollectionCondition<T> condition(Collection<T> object) {
        activate();
        return Torpedo.condition(object);
    }

    public OnGoingLogicalCondition exists(Query<?> subQuery) {
        activate();
        return Torpedo.exists(currentProxy, subQuery);
    }

    public OnGoingLogicalCondition notExists(Query<?> subQuery) {
        activate();
        return Torpedo.notExists(currentProxy, subQuery);
    }

    /**
     * Builds a correlated or uncorrelated subquery in a nested {@link TorpedoSession}
     * and automatically restores the enclosing session on return.
     */
    public <S, R> Query<R> subquery(Class<S> entityClass, BiFunction<TorpedoSession, S, Query<R>> builder) {
        try (TorpedoSession sub = new TorpedoSession()) {
            S subRoot = sub.from(entityClass);
            return builder.apply(sub, subRoot);
        }
    }

    public <K, V> MapJoin<K, V> joinMap(Map<K, V> map) {
        activate();
        return Torpedo.joinMap(map);
    }

    public <T, R> ComparableFunction<R> path(T entity, SerializableFunction<T, R> getter) {
        activate();
        return Torpedo.path(entity, getter);
    }

    public <T, U, R> ComparableFunction<R> path(T entity,
                                                SerializableFunction<T, U> first,
                                                SerializableFunction<U, R> second) {
        activate();
        return Torpedo.path(entity, first, second);
    }

    public <T, U, V, R> ComparableFunction<R> path(T entity,
                                                   SerializableFunction<T, U> first,
                                                   SerializableFunction<U, V> second,
                                                   SerializableFunction<V, R> third) {
        activate();
        return Torpedo.path(entity, first, second, third);
    }

    public <T> Function<String> stringPath(T entity, SerializableFunction<T, String> getter) {
        activate();
        return Torpedo.stringPath(entity, getter);
    }

    public <T, U> Function<String> stringPath(T entity,
                                              SerializableFunction<T, U> first,
                                              SerializableFunction<U, String> second) {
        activate();
        return Torpedo.stringPath(entity, first, second);
    }

    public <T, U, V> Function<String> stringPath(T entity,
                                                 SerializableFunction<T, U> first,
                                                 SerializableFunction<U, V> second,
                                                 SerializableFunction<V, String> third) {
        activate();
        return Torpedo.stringPath(entity, first, second, third);
    }

    public TorpedoSession when(boolean condition, Runnable action) {
        if (condition) {
            activate();
            action.run();
        }
        return this;
    }

    public <T> TorpedoSession ifPresent(T value, Consumer<T> action) {
        if (value != null && (!(value instanceof String s) || !s.isBlank())) {
            activate();
            action.accept(value);
        }
        return this;
    }

    public OnGoingLogicalCondition not(OnGoingLogicalCondition condition) {
        activate();
        return Torpedo.not(condition);
    }

    public OnGoingGroupByCondition groupBy(Object... values) {
        activate();
        return Torpedo.groupBy(values);
    }

    public void orderBy(Object... values) {
        activate();
        Torpedo.orderBy(values);
    }

    public <T> UpdateQuery<T> update(T proxy) {
        activate();
        return Torpedo.update(proxy);
    }

    public <T> DeleteQuery<T> delete(T proxy) {
        activate();
        return Torpedo.delete(proxy);
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            TorpedoMagic.exitSession();
            TorpedoMagic.setQuery(previousProxy);
        }
    }
}
