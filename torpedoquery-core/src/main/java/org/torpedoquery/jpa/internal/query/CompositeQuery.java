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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

import jakarta.persistence.CacheRetrieveMode;
import jakarta.persistence.CacheStoreMode;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;

import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.TorpedoMagic;

/**
 * Combines two queries using a JPA 3.2 set operator ({@code union},
 * {@code union all}, {@code intersect}, or {@code except}).
 *
 * @param <T> the element type
 */
public class CompositeQuery<T> implements Query<T> {

    private static final long serialVersionUID = 1L;

    private final Query<T> left;
    private final String operator;
    private final Query<T> right;

    private Integer startPosition;
    private Integer maxResult;
    private LockModeType lockMode;
    private FlushModeType flushMode;
    private final Map<String, Object> hints = new LinkedHashMap<>();

    public CompositeQuery(Query<T> left, String operator, Query<T> right) {
        this.left = left;
        this.operator = operator;
        this.right = right;
    }

    @Override
    public String getQuery() {
        resetAliasesAndParams();
        return getQuery(new AtomicInteger());
    }

    @Override
    public String getQuery(AtomicInteger incrementor) {
        return left.getQuery(incrementor) + " " + operator + " " + right.getQuery(incrementor);
    }

    @Override
    public void resetAliasesAndParams() {
        left.resetAliasesAndParams();
        right.resetAliasesAndParams();
    }

    @Override
    public Map<String, Object> getParameters() {
        List<ValueParameter<?>> parameters = getValueParameters();
        boolean needsRender = parameters.stream().anyMatch(p -> p.getName() == null);
        if (needsRender) {
            getQuery();
            parameters = getValueParameters();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        for (ValueParameter<?> param : parameters) {
            if (param.getName() != null) {
                params.put(param.getName(), param.getValue());
            }
        }
        return params;
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        params.addAll(left.getValueParameters());
        params.addAll(right.getValueParameters());
        return params;
    }

    @Override
    public Class<T> getResultType() {
        return left.getResultType() != null ? left.getResultType() : right.getResultType();
    }

    @Override
    public <E> List<E> map(EntityManager entityManager, Function<T, E> function) {
        return list(entityManager).stream().map(function).toList();
    }

    @Override
    public Optional<T> get(EntityManager entityManager) {
        return Optional.ofNullable(toTypedQuery(entityManager).getSingleResultOrNull());
    }

    @Override
    public List<T> list(EntityManager entityManager) {
        return toTypedQuery(entityManager).getResultList();
    }

    @Override
    public Stream<T> stream(EntityManager entityManager) {
        return toTypedQuery(entityManager).getResultStream();
    }

    @Override
    public List<Tuple> tupleList(EntityManager entityManager) {
        try {
            TypedQuery<Tuple> query = entityManager.createQuery(getQuery(), Tuple.class);
            applyOptionsAndParams(query);
            return query.getResultList();
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    @Override
    public long count(EntityManager entityManager) {
        return list(entityManager).size();
    }

    @Override
    public boolean exists(EntityManager entityManager) {
        try {
            jakarta.persistence.Query q = entityManager.createQuery(getQuery());
            q.setMaxResults(1);
            for (ValueParameter<?> param : getValueParameters()) {
                if (param.getName() != null) {
                    q.setParameter(param.getName(), param.getValue());
                }
            }
            return !q.getResultList().isEmpty();
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public TypedQuery<T> toTypedQuery(EntityManager entityManager) {
        try {
            String ql = getQuery();
            Class<T> type = getResultType();
            TypedQuery<T> query = type != null
                    ? entityManager.createQuery(ql, type)
                    : (TypedQuery<T>) entityManager.createQuery(ql);
            applyOptionsAndParams(query);
            return query;
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    private void applyOptionsAndParams(jakarta.persistence.Query query) {
        if (startPosition != null) {
            query.setFirstResult(startPosition);
        }
        if (maxResult != null) {
            query.setMaxResults(maxResult);
        }
        if (lockMode != null) {
            query.setLockMode(lockMode);
        }
        if (flushMode != null) {
            query.setFlushMode(flushMode);
        }
        for (Map.Entry<String, Object> hint : hints.entrySet()) {
            query.setHint(hint.getKey(), hint.getValue());
        }
        for (ValueParameter<?> param : getValueParameters()) {
            if (param.getName() != null) {
                query.setParameter(param.getName(), param.getValue());
            }
        }
    }

    @Override
    public Query<T> setFirstResult(int startPosition) {
        this.startPosition = startPosition;
        return this;
    }

    @Override
    public Query<T> setMaxResults(int maxResult) {
        this.maxResult = maxResult;
        return this;
    }

    @Override
    public Optional<OnGoingLogicalCondition> condition() {
        return left.condition();
    }

    @Override
    public Query<T> setLockMode(LockModeType lockMode) {
        this.lockMode = lockMode;
        return this;
    }

    @Override
    public Query<T> setHint(String name, Object value) {
        this.hints.put(name, value);
        return this;
    }

    @Override
    public Query<T> setFetchGraph(EntityGraph<?> graph) {
        return setHint("jakarta.persistence.fetchgraph", graph);
    }

    @Override
    public Query<T> setLoadGraph(EntityGraph<?> graph) {
        return setHint("jakarta.persistence.loadgraph", graph);
    }

    @Override
    public Query<T> setFlushMode(FlushModeType flushMode) {
        this.flushMode = flushMode;
        return this;
    }

    @Override
    public Query<T> setTimeout(int timeoutMillis) {
        return setHint("jakarta.persistence.query.timeout", timeoutMillis);
    }

    @Override
    public Query<T> setCacheRetrieveMode(CacheRetrieveMode mode) {
        return setHint("jakarta.persistence.cache.retrieveMode", mode);
    }

    @Override
    public Query<T> setCacheStoreMode(CacheStoreMode mode) {
        return setHint("jakarta.persistence.cache.storeMode", mode);
    }

    @Override
    public Object getProxy() {
        return null;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return "( " + getQuery(incrementor) + " )";
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return null;
    }
}
