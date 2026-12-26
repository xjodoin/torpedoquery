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
import java.util.Collections;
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

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.handlers.DistinctFunctionHandler;

/**
 * Standard single-root JPQL {@link Query} implementation supporting Jakarta
 * Persistence 3.2 features, clean re-rendering, and full parameter tracking.
 *
 * @param <T> the result element type
 */
public class DefaultQuery<T> implements Query<T> {

    private static final long serialVersionUID = 1L;

    private final List<Selector<?>> toSelect;
    private final QueryBuilder<T> queryBuilder;
    private final Class<T> resultType;

    // Paging & execution options (nullable so defaults are never forced onto JPA)
    private Integer startPosition;
    private Integer maxResult;
    private LockModeType lockMode;
    private FlushModeType flushMode;
    private final Map<String, Object> hints = new LinkedHashMap<>();

    public DefaultQuery(QueryBuilder<T> builder, List<Selector> toSelect) {
        this(builder, toSelect, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public DefaultQuery(QueryBuilder<T> builder, List toSelect, Class<T> resultType) {
        this.queryBuilder = builder;
        this.toSelect = new ArrayList<>(toSelect);
        this.resultType = resultType;
    }

    @Override
    public String getQuery(AtomicInteger incrementor) {
        String rootAlias = queryBuilder.getAlias(incrementor);
        StringBuilder builder = new StringBuilder();
        appendSelect(builder, incrementor);
        builder.append(" from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias);
        builder.append(queryBuilder.getJoins(incrementor));
        builder.append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor));
        builder.append(queryBuilder.appendGroupBy(new StringBuilder(), incrementor));
        builder.append(queryBuilder.appendOrderBy(new StringBuilder(), incrementor));
        return builder.toString().trim();
    }

    @Override
    public String getQuery() {
        resetAliasesAndParams();
        return getQuery(new AtomicInteger());
    }

    @Override
    public String getCountQuery(AtomicInteger incrementor) {
        resetAliasesAndParams();
        return buildCountQuery(incrementor);
    }

    private String buildCountQuery(AtomicInteger incrementor) {
        String rootAlias = queryBuilder.getAlias(incrementor);
        String selectExpr;
        if (toSelect.size() == 1 && toSelect.get(0) instanceof DistinctFunctionHandler) {
            selectExpr = "count(" + toSelect.get(0).createQueryFragment(incrementor) + ")";
        } else {
            selectExpr = "count(" + rootAlias + ")";
        }
        StringBuilder builder = new StringBuilder();
        builder.append("select ").append(selectExpr)
                .append(" from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias)
                .append(queryBuilder.getJoinsForCount(incrementor))
                .append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor))
                .append(queryBuilder.appendGroupBy(new StringBuilder(), incrementor));
        return builder.toString().trim();
    }

    public void appendSelect(StringBuilder builder, AtomicInteger incrementor) {
        for (Selector<?> selector : toSelect) {
            if (builder.length() == 0) {
                builder.append("select ").append(selector.createQueryFragment(incrementor));
            } else {
                builder.append(", ").append(selector.createQueryFragment(incrementor));
            }
        }
    }

    @Override
    public Map<String, Object> getParameters() {
        // Ensure names are assigned cleanly for the current query shape
        List<ValueParameter<?>> parameters = getValueParameters();
        boolean needsRender = false;
        for (ValueParameter<?> param : parameters) {
            if (param.getName() == null) {
                needsRender = true;
                break;
            }
        }
        if (needsRender) {
            getQuery();
            parameters = getValueParameters();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        for (ValueParameter<?> parameter : parameters) {
            if (parameter.getName() != null) {
                params.put(parameter.getName(), parameter.getValue());
            }
        }
        return params;
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> all = new ArrayList<>();
        for (Selector<?> selector : toSelect) {
            all.addAll(selector.getValueParameters());
        }
        all.addAll(queryBuilder.getValueParameters());
        return all;
    }

    @Override
    public void resetAliasesAndParams() {
        queryBuilder.resetAliasesAndParams();
        for (Selector<?> selector : toSelect) {
            selector.resetAliasesAndParams();
        }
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
            String ql = getQuery();
            TypedQuery<Tuple> query = entityManager.createQuery(ql, Tuple.class);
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
        try {
            if (queryBuilder.hasGroupBy()) {
                String countQl = buildCountQueryForGrouped();
                TypedQuery<Long> q = entityManager.createQuery(countQl, Long.class);
                bindParameters(q);
                return q.getResultList().size();
            }
            String countQl = getCountQuery(new AtomicInteger());
            TypedQuery<Long> q = entityManager.createQuery(countQl, Long.class);
            bindParameters(q);
            Long result = q.getSingleResultOrNull();
            return result != null ? result : 0L;
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    private String buildCountQueryForGrouped() {
        resetAliasesAndParams();
        AtomicInteger incrementor = new AtomicInteger();
        String rootAlias = queryBuilder.getAlias(incrementor);
        StringBuilder builder = new StringBuilder();
        builder.append("select count(").append(rootAlias).append(")")
                .append(" from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias)
                .append(queryBuilder.getJoinsForCount(incrementor))
                .append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor))
                .append(queryBuilder.appendGroupBy(new StringBuilder(), incrementor));
        return builder.toString().trim();
    }

    @Override
    public boolean exists(EntityManager entityManager) {
        try {
            resetAliasesAndParams();
            AtomicInteger incrementor = new AtomicInteger();
            String rootAlias = queryBuilder.getAlias(incrementor);
            StringBuilder builder = new StringBuilder();
            builder.append("select 1 from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias)
                    .append(queryBuilder.getJoinsForCount(incrementor))
                    .append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor))
                    .append(queryBuilder.appendGroupBy(new StringBuilder(), incrementor));
            jakarta.persistence.Query q = entityManager.createQuery(builder.toString().trim());
            q.setMaxResults(1);
            bindParameters(q);
            return !q.getResultList().isEmpty();
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    @Override
    public <E> List<E> map(EntityManager entityManager, Function<T, E> function) {
        List<T> toConvert = list(entityManager);
        List<E> result = new ArrayList<>(toConvert.size());
        for (T value : toConvert) {
            result.add(function.apply(value));
        }
        return result;
    }

    @Override
    @SuppressWarnings("unchecked")
    public TypedQuery<T> toTypedQuery(EntityManager entityManager) {
        try {
            String ql = getQuery();
            TypedQuery<T> query = resultType != null
                    ? entityManager.createQuery(ql, resultType)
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
        bindParameters(query);
    }

    private void bindParameters(jakarta.persistence.Query query) {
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
    public Integer getFirstResult() {
        return startPosition;
    }

    @Override
    public Integer getMaxResults() {
        return maxResult;
    }

    @Override
    public LockModeType getLockMode() {
        return lockMode;
    }

    @Override
    public FlushModeType getFlushMode() {
        return flushMode;
    }

    @Override
    public Map<String, Object> getHints() {
        return Collections.unmodifiableMap(hints);
    }

    @Override
    public Class<T> getResultType() {
        return resultType;
    }

    @Override
    public QueryBuilder<?> getRootQueryBuilder() {
        return queryBuilder;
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

    @Override
    public Optional<OnGoingLogicalCondition> condition() {
        return queryBuilder.condition();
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
        this.hints.put("jakarta.persistence.fetchgraph", graph);
        return this;
    }

    @Override
    public Query<T> setLoadGraph(EntityGraph<?> graph) {
        this.hints.put("jakarta.persistence.loadgraph", graph);
        return this;
    }

    @Override
    public Query<T> setFlushMode(FlushModeType flushMode) {
        this.flushMode = flushMode;
        return this;
    }

    @Override
    public Query<T> setTimeout(int timeoutMillis) {
        this.hints.put("jakarta.persistence.query.timeout", timeoutMillis);
        return this;
    }

    @Override
    public Query<T> setCacheRetrieveMode(CacheRetrieveMode mode) {
        this.hints.put("jakarta.persistence.cache.retrieveMode", mode);
        return this;
    }

    @Override
    public Query<T> setCacheStoreMode(CacheStoreMode mode) {
        this.hints.put("jakarta.persistence.cache.storeMode", mode);
        return this;
    }
}
