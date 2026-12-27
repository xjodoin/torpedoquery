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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

import jakarta.persistence.CacheRetrieveMode;
import jakarta.persistence.CacheStoreMode;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.TorpedoGuard;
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
        } else if (queryBuilder.hasCollectionJoin()) {
            selectExpr = "count(distinct " + rootAlias + ")";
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
    @SuppressWarnings("unchecked")
    public List<T> listTwoPhase(EntityManager entityManager, String explicitIdProperty) {
        if (!hasCollectionFetchJoin()) {
            return list(entityManager);
        }
        // Validate guardrails other than collection-fetch pagination (two-phase IS the fix)
        TorpedoGuard.checkReadQuery(this, false);

        String idProperty = explicitIdProperty != null && !explicitIdProperty.isBlank()
                ? explicitIdProperty
                : resolveIdProperty(entityManager);

        try {
            // Phase 1: paginate distinct root IDs with fetch stripped
            resetAliasesAndParams();
            AtomicInteger phase1Inc = new AtomicInteger();
            String rootAlias = queryBuilder.getAlias(phase1Inc);
            String joinsForCount = queryBuilder.getJoinsForCount(phase1Inc);
            String whereClause = queryBuilder.appendWhereClause(new StringBuilder(), phase1Inc).toString();
            String groupByClause = queryBuilder.appendGroupBy(new StringBuilder(), phase1Inc).toString();
            String orderByClause = queryBuilder.appendOrderBy(new StringBuilder(), phase1Inc).toString();

            String idExpr = rootAlias + "." + idProperty;
            StringBuilder phase1 = new StringBuilder();
            if (orderByClause.isEmpty()) {
                phase1.append("select distinct ").append(idExpr)
                        .append(" from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias)
                        .append(joinsForCount)
                        .append(whereClause)
                        .append(groupByClause);
            } else {
                String mergedGroupBy = buildTwoPhaseGroupBy(idExpr, groupByClause, orderByClause);
                phase1.append("select ").append(idExpr)
                        .append(" from ").append(queryBuilder.getEntityName()).append(' ').append(rootAlias)
                        .append(joinsForCount)
                        .append(whereClause)
                        .append(mergedGroupBy)
                        .append(orderByClause);
            }

            jakarta.persistence.Query idQuery = entityManager.createQuery(phase1.toString().trim());
            if (startPosition != null) {
                idQuery.setFirstResult(startPosition);
            }
            if (maxResult != null) {
                idQuery.setMaxResults(maxResult);
            }
            if (flushMode != null) {
                idQuery.setFlushMode(flushMode);
            }
            bindParameters(idQuery);

            List<Object> ids = idQuery.getResultList();
            if (ids.isEmpty()) {
                return List.of();
            }

            // Phase 2: hydrate full entity graph with fetch joins for matched IDs (no LIMIT/OFFSET)
            resetAliasesAndParams();
            AtomicInteger phase2Inc = new AtomicInteger();
            String p2Alias = queryBuilder.getAlias(phase2Inc);
            String fullJoins = queryBuilder.getJoins(phase2Inc);
            String idParam = "__torpedo_ids";
            String phase2 = "select distinct " + p2Alias
                    + " from " + queryBuilder.getEntityName() + ' ' + p2Alias
                    + fullJoins
                    + " where " + p2Alias + '.' + idProperty + " in (:" + idParam + ")";

            TypedQuery<T> fetchQuery = resultType != null
                    ? entityManager.createQuery(phase2, resultType)
                    : (TypedQuery<T>) entityManager.createQuery(phase2);
            fetchQuery.setParameter(idParam, ids);
            if (lockMode != null) {
                fetchQuery.setLockMode(lockMode);
            }
            if (flushMode != null) {
                fetchQuery.setFlushMode(flushMode);
            }
            for (Map.Entry<String, Object> hint : hints.entrySet()) {
                fetchQuery.setHint(hint.getKey(), hint.getValue());
            }
            List<T> hydrated = fetchQuery.getResultList();

            // Restore exact Phase 1 ordering
            PersistenceUnitUtil puu = entityManager.getEntityManagerFactory().getPersistenceUnitUtil();
            Map<Object, T> byId = new LinkedHashMap<>(hydrated.size());
            for (T entity : hydrated) {
                Object id = puu.getIdentifier(entity);
                if (id != null) {
                    byId.put(id, entity);
                }
            }
            List<T> ordered = new ArrayList<>(ids.size());
            for (Object id : ids) {
                T entity = byId.get(id);
                if (entity != null) {
                    ordered.add(entity);
                }
            }
            return ordered;
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    private String resolveIdProperty(EntityManager em) {
        Class<?> entityClass = queryBuilder.getEntityClass();
        if (entityClass == null) {
            return "id";
        }
        try {
            EntityType<?> entityType = em.getMetamodel().entity(entityClass);
            if (!entityType.hasSingleIdAttribute()) {
                throw new TorpedoQueryException(
                        "Entity " + entityClass.getName() + " has a composite @Id. "
                                + "Pass an explicit idProperty to listTwoPhase(entityManager, idProperty).");
            }
            SingularAttribute<?, ?> idAttr = entityType.getId(entityType.getIdType().getJavaType());
            return idAttr.getName();
        } catch (TorpedoQueryException e) {
            throw e;
        } catch (Exception ignored) {
            return "id";
        }
    }

    private static String buildTwoPhaseGroupBy(String idExpr, String existingGroupBy, String orderByClause) {
        Set<String> groupExprs = new LinkedHashSet<>();
        groupExprs.add(idExpr.trim());

        String trimmedGroup = existingGroupBy.trim();
        if (trimmedGroup.toLowerCase().startsWith("group by ")) {
            String body = trimmedGroup.substring("group by ".length());
            int havingIdx = body.toLowerCase().indexOf(" having ");
            if (havingIdx >= 0) {
                body = body.substring(0, havingIdx);
            }
            for (String expr : splitTopLevelCommas(body)) {
                if (!expr.isBlank()) {
                    groupExprs.add(expr.trim());
                }
            }
        }

        String trimmedOrder = orderByClause.trim();
        if (trimmedOrder.toLowerCase().startsWith("order by ")) {
            String body = trimmedOrder.substring("order by ".length());
            for (String item : splitTopLevelCommas(body)) {
                String bare = stripOrderModifiers(item);
                if (!bare.isBlank()) {
                    groupExprs.add(bare);
                }
            }
        }

        return " group by " + String.join(", ", groupExprs);
    }

    private static List<String> splitTopLevelCommas(String input) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(input.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(input.substring(start));
        return parts;
    }

    private static String stripOrderModifiers(String item) {
        String s = item.trim();
        String lower = s.toLowerCase();
        if (lower.endsWith(" nulls first")) {
            s = s.substring(0, s.length() - " nulls first".length()).trim();
            lower = s.toLowerCase();
        } else if (lower.endsWith(" nulls last")) {
            s = s.substring(0, s.length() - " nulls last".length()).trim();
            lower = s.toLowerCase();
        }
        if (lower.endsWith(" asc")) {
            s = s.substring(0, s.length() - " asc".length()).trim();
        } else if (lower.endsWith(" desc")) {
            s = s.substring(0, s.length() - " desc".length()).trim();
        }
        return s;
    }

    @Override
    public boolean hasCollectionFetchJoin() {
        return queryBuilder.hasCollectionFetchJoin();
    }

    @Override
    public Stream<T> stream(EntityManager entityManager) {
        return toTypedQuery(entityManager).getResultStream();
    }

    @Override
    public List<Tuple> tupleList(EntityManager entityManager) {
        TorpedoGuard.checkReadQuery(this, true);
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
        TorpedoGuard.checkReadQuery(this, true);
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
