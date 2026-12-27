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
package org.torpedoquery.hibernate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.hibernate.SharedSessionContract;
import org.hibernate.query.SelectionQuery;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.Function;
import org.torpedoquery.jpa.OnGoingLogicalCondition;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.Torpedo;
import org.torpedoquery.jpa.TorpedoSession;
import org.torpedoquery.jpa.ref.RefQuery;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.conditions.LikeCondition;
import org.torpedoquery.jpa.internal.conditions.LogicalCondition;
import org.torpedoquery.jpa.internal.handlers.WhereClauseHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Hibernate ORM 7 extensions for TorpedoQuery:
 * <ul>
 *     <li>Native HQL {@code ilike} operator</li>
 *     <li>Window functions ({@code row_number()}, {@code rank()}, {@code dense_rank()}, {@code over(...)})</li>
 *     <li>Aggregate {@code filter (where ...)}</li>
 *     <li>Common Table Expressions ({@code with} / {@code with recursive})</li>
 *     <li>Direct execution via Hibernate {@link SelectionQuery} (works with both {@code Session} and {@code StatelessSession})</li>
 * </ul>
 */
public final class HibernateTorpedo {

    private HibernateTorpedo() {
    }

    // ---- Native HQL ILIKE ----

    /**
     * Native Hibernate HQL {@code ilike} condition builder (uses {@code ilike}
     * directly rather than {@code lower(x) like lower(y)}).
     */
    public static NativeIlikeBuilder ilike(String field) {
        TorpedoMethodHandler handler = TorpedoMagic.getTorpedoMethodHandler();
        ConditionBuilder<String> cb = handler.handle(new WhereClauseHandler<>(field));
        return new NativeIlikeBuilder(cb, handler);
    }

    public static NativeIlikeBuilder ilike(Function<String> function) {
        TorpedoMethodHandler handler = TorpedoMagic.getTorpedoMethodHandler(function);
        ConditionBuilder<String> cb = handler.handle(new WhereClauseHandler<>(function));
        return new NativeIlikeBuilder(cb, handler);
    }

    public static final class NativeIlikeBuilder {
        private final ConditionBuilder<String> conditionBuilder;
        private final TorpedoMethodHandler handler;

        NativeIlikeBuilder(ConditionBuilder<String> conditionBuilder, TorpedoMethodHandler handler) {
            this.conditionBuilder = conditionBuilder;
            this.handler = handler;
        }

        public OnGoingLogicalCondition any(String toMatch) {
            return apply("%" + toMatch + "%");
        }

        public OnGoingLogicalCondition startsWith(String toMatch) {
            return apply(toMatch + "%");
        }

        public OnGoingLogicalCondition endsWith(String toMatch) {
            return apply("%" + toMatch);
        }

        public OnGoingLogicalCondition pattern(String pattern) {
            return apply(pattern);
        }

        private OnGoingLogicalCondition apply(String wrapped) {
            Selector<?> selector = conditionBuilder.getSelector();
            Condition ilikeCond = new LikeCondition<>(selector, new ValueParameter<>("ilike", wrapped)) {
                private static final long serialVersionUID = 1L;

                @Override
                protected String getComparator() {
                    return "ilike";
                }
            };
            return conditionBuilder.applyCondition(ilikeCond);
        }
    }

    // ---- Window Functions ----

    public static WindowFunction<Long> rowNumber() {
        return new WindowFunction<>("row_number()", null, TorpedoMagic.getQuery(), TorpedoMagic.getTorpedoMethodHandler());
    }

    public static WindowFunction<Long> rank() {
        return new WindowFunction<>("rank()", null, TorpedoMagic.getQuery(), TorpedoMagic.getTorpedoMethodHandler());
    }

    public static WindowFunction<Long> denseRank() {
        return new WindowFunction<>("dense_rank()", null, TorpedoMagic.getQuery(), TorpedoMagic.getTorpedoMethodHandler());
    }

    public static <T> WindowFunction<T> over(Function<T> aggregate) {
        TorpedoProxy proxy = aggregate.getProxy() instanceof TorpedoProxy tp ? tp : TorpedoMagic.getQuery();
        TorpedoMethodHandler handler = TorpedoMagic.getTorpedoMethodHandler(proxy);
        return new WindowFunction<>(null, aggregate, proxy, handler);
    }

    // ---- Aggregate FILTER (WHERE ...) ----

    public static <T> ComparableFunction<T> filter(Function<T> aggregate, OnGoingLogicalCondition predicate) {
        return new FilterFunction<>(aggregate, (Condition) predicate);
    }

    // ---- CTE (WITH / WITH RECURSIVE) ----

    public static CteBuilder with(String cteName, Query<?> cteBody) {
        return new CteBuilder().and(cteName, null, cteBody);
    }

    public static CteBuilder with(String cteName, String[] columns, Query<?> cteBody) {
        return new CteBuilder().and(cteName, columns, cteBody);
    }

    public static CteBuilder withRecursive(String cteName, String[] columns, Query<?> baseQuery, String recursiveHqlBranch) {
        return new CteBuilder().andRecursive(cteName, columns, baseQuery, recursiveHqlBranch);
    }

    public static <T> CteBuilder withRecursive(String cteName, String[] columns, Query<T> baseQuery, Query<T> recursiveQuery) {
        return new CteBuilder().and(cteName, columns, baseQuery.unionAll(recursiveQuery));
    }

    public static final class CteBuilder {
        private final List<CteQuery.CteDefinition> definitions = new ArrayList<>();

        public CteBuilder and(String cteName, String[] columns, Query<?> cteBody) {
            definitions.add(new CteQuery.CteDefinition(cteName, columns, cteBody, null));
            return this;
        }

        public CteBuilder andRecursive(String cteName, String[] columns, Query<?> baseQuery, String recursiveHqlBranch) {
            definitions.add(new CteQuery.CteDefinition(cteName, columns, baseQuery, recursiveHqlBranch));
            return this;
        }

        public <T> CteQuery<T> select(String mainHql, Class<T> resultType) {
            return new CteQuery<>(definitions, mainHql, null, resultType);
        }

        public <T> CteQuery<T> select(Query<T> mainQuery) {
            return new CteQuery<>(definitions, null, mainQuery, mainQuery.getResultType());
        }
    }

    // ---- Direct SelectionQuery / StatelessSession execution ----

    @SuppressWarnings("unchecked")
    public static <T> SelectionQuery<T> toSelectionQuery(Query<T> query, SharedSessionContract session) {
        try {
            String hql = query.getQuery();
            Class<T> type = query.getResultType();
            SelectionQuery<T> sq = type != null
                    ? session.createSelectionQuery(hql, type)
                    : (SelectionQuery<T>) session.createSelectionQuery(hql);
            if (query.getFirstResult() != null) {
                sq.setFirstResult(query.getFirstResult());
            }
            if (query.getMaxResults() != null) {
                sq.setMaxResults(query.getMaxResults());
            }
            if (query.getLockMode() != null) {
                sq.setLockMode(query.getLockMode());
            }
            if (query.getFlushMode() != null) {
                sq.setFlushMode(query.getFlushMode());
            }
            query.getHints().forEach(sq::setHint);
            for (ValueParameter<?> param : query.getValueParameters()) {
                if (param.getName() != null) {
                    sq.setParameter(param.getName(), param.getValue());
                }
            }
            return sq;
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    public static <T> List<T> list(Query<T> query, SharedSessionContract session) {
        return toSelectionQuery(query, session).getResultList();
    }

    public static <T> Optional<T> get(Query<T> query, SharedSessionContract session) {
        return Optional.ofNullable(toSelectionQuery(query, session).getSingleResultOrNull());
    }

    public static <T> Stream<T> stream(Query<T> query, SharedSessionContract session) {
        return toSelectionQuery(query, session).getResultStream();
    }

    /**
     * Scoped helper for dynamic queries against Hibernate {@code Session} or
     * {@code StatelessSession} (ideal companion to Jakarta Data 1.0 {@code @Find}
     * repositories when filters are built dynamically at runtime).
     */
    public static <T> List<T> list(Class<T> entityClass,
                                   SharedSessionContract session,
                                   BiConsumer<TorpedoSession, T> querySpec) {
        try (TorpedoSession ts = Torpedo.session()) {
            T root = ts.from(entityClass);
            querySpec.accept(ts, root);
            return list(ts.select(root), session);
        }
    }

    public static <T> Optional<T> get(Class<T> entityClass,
                                      SharedSessionContract session,
                                      BiConsumer<TorpedoSession, T> querySpec) {
        try (TorpedoSession ts = Torpedo.session()) {
            T root = ts.from(entityClass);
            querySpec.accept(ts, root);
            return get(ts.select(root), session);
        }
    }

    /**
     * Zero-proxy scoped helper for Hibernate {@code Session} or
     * {@code StatelessSession} using {@link RefQuery}.
     */
    public static <T> List<T> listRef(Class<T> entityClass,
                                      SharedSessionContract session,
                                      Consumer<RefQuery<T>> querySpec) {
        RefQuery<T> rq = RefQuery.from(entityClass);
        querySpec.accept(rq);
        return list(rq.select(), session);
    }

    public static <T> Optional<T> getRef(Class<T> entityClass,
                                         SharedSessionContract session,
                                         Consumer<RefQuery<T>> querySpec) {
        RefQuery<T> rq = RefQuery.from(entityClass);
        querySpec.accept(rq);
        return get(rq.select(), session);
    }
}
