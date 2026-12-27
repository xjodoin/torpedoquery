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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import jakarta.persistence.EntityManager;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.SerializableFunction;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.conditions.AndCondition;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.conditions.ExistsCondition;
import org.torpedoquery.jpa.internal.conditions.GroupingCondition;
import org.torpedoquery.jpa.internal.conditions.LogicalCondition;
import org.torpedoquery.jpa.internal.conditions.NotCondition;
import org.torpedoquery.jpa.internal.conditions.OrCondition;
import org.torpedoquery.jpa.internal.handlers.DistinctFunctionHandler;
import org.torpedoquery.jpa.internal.query.DefaultQuery;
import org.torpedoquery.jpa.internal.query.DefaultQueryBuilder;
import org.torpedoquery.jpa.internal.query.GroupBy;
import org.torpedoquery.jpa.internal.query.OrderBy;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.selectors.ObjectSelector;

/**
 * Zero-proxy, GraalVM Native Image compatible query builder backed by
 * {@link SerializableFunction} method references and TorpedoQuery's native AST.
 *
 * <p>Unlike {@link org.torpedoquery.jpa.Torpedo#session()}, {@code RefQuery}
 * never creates ByteBuddy proxies or touches {@code ThreadLocal} state, so it
 * works cleanly on {@code final} classes, Java {@code record}s, and Kotlin
 * {@code data class}es without {@code all-open}.</p>
 *
 * @param <T> root entity type
 */
public final class RefQuery<T> {

    private final Class<T> entityClass;
    private final DefaultQueryBuilder<T> rootBuilder;
    private final EntityRef<T> root;
    private OrderBy orderBy;
    private GroupBy groupBy;
    private Condition havingCondition;

    private RefQuery(Class<T> entityClass) {
        if (entityClass == null) {
            throw new IllegalArgumentException("entityClass must not be null");
        }
        this.entityClass = entityClass;
        this.rootBuilder = new DefaultQueryBuilder<>(entityClass);
        this.root = new EntityRef<>(entityClass, rootBuilder);
    }

    /**
     * Creates a new zero-proxy query rooted at {@code entityClass}.
     *
     * @param entityClass JPA entity class (may be {@code final})
     * @param <T>         entity type
     * @return new {@link RefQuery}
     */
    public static <T> RefQuery<T> from(Class<T> entityClass) {
        return new RefQuery<>(entityClass);
    }

    /**
     * Returns the root {@link EntityRef} handle for building joins and paths.
     *
     * @return root entity handle
     */
    public EntityRef<T> root() {
        return root;
    }

    public Class<T> getEntityClass() {
        return entityClass;
    }

    public DefaultQueryBuilder<T> getQueryBuilder() {
        return rootBuilder;
    }

    // ---- Conditions on root ----

    public <V> RefCondition<V> where(SerializableFunction<T, V> getter) {
        return where(root.get(getter));
    }

    public <V> RefCondition<V> where(RefPath<V> path) {
        return new RefCondition<>(rootBuilder, path, this::addWhereCondition);
    }

    public <X, V> RefCondition<V> where(EntityRef<X> ref, SerializableFunction<X, V> getter) {
        return where(ref.get(getter));
    }

    public <E> RefCondition<Collection<E>> whereCollection(SerializableFunction<T, ? extends Collection<E>> getter) {
        return where(root.path(getter.resolvePropertyName()));
    }

    public RefQuery<T> where(Consumer<PredicateScope<T>> group) {
        PredicateScope<T> scope = new PredicateScope<>(root);
        group.accept(scope);
        ConditionBuilder<T> built = scope.build();
        if (built != null) {
            rootBuilder.setWhereClause(built);
        }
        return this;
    }

    public RefQuery<T> andGroup(Consumer<PredicateScope<T>> group) {
        return where(group);
    }

    public RefQuery<T> orGroup(Consumer<PredicateScope<T>> group) {
        PredicateScope<T> scope = new PredicateScope<>(root);
        group.accept(scope);
        ConditionBuilder<T> built = scope.build();
        if (built != null) {
            appendOrCondition(built);
        }
        return this;
    }

    public RefQuery<T> not(Consumer<PredicateScope<T>> group) {
        PredicateScope<T> scope = new PredicateScope<>(root);
        group.accept(scope);
        ConditionBuilder<T> built = scope.build();
        if (built != null) {
            addWhereCondition(new NotCondition(built));
        }
        return this;
    }

    public RefQuery<T> exists(Query<?> subQuery) {
        addWhereCondition(new ExistsCondition(subQuery, false));
        return this;
    }

    public RefQuery<T> notExists(Query<?> subQuery) {
        addWhereCondition(new ExistsCondition(subQuery, true));
        return this;
    }

    public <S> Query<Integer> existsSubquery(Class<S> subClass, BiConsumer<RefQuery<S>, EntityRef<S>> config) {
        RefQuery<S> sub = RefQuery.from(subClass);
        config.accept(sub, sub.root());
        return sub.selectLiteral(1, Integer.class);
    }

    public RefQuery<T> whereExists(Class<?> subClass, BiConsumer<RefQuery<Object>, EntityRef<Object>> config) {
        return exists(buildSubquery(subClass, config));
    }

    public RefQuery<T> whereNotExists(Class<?> subClass, BiConsumer<RefQuery<Object>, EntityRef<Object>> config) {
        return notExists(buildSubquery(subClass, config));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private <S> Query<Integer> buildSubquery(Class<S> subClass, BiConsumer config) {
        RefQuery<S> sub = RefQuery.from(subClass);
        config.accept(sub, sub.root());
        return sub.selectLiteral(1, Integer.class);
    }

    // ---- Dynamic query helpers ----

    public <V> RefQuery<T> ifPresent(V value, BiConsumer<RefQuery<T>, V> action) {
        if (value == null) {
            return this;
        }
        if (value instanceof String s && s.isBlank()) {
            return this;
        }
        if (value instanceof Collection<?> c && c.isEmpty()) {
            return this;
        }
        action.accept(this, value);
        return this;
    }

    public RefQuery<T> when(boolean condition, Consumer<RefQuery<T>> action) {
        if (condition) {
            action.accept(this);
        }
        return this;
    }

    // ---- Order By ----

    public RefQuery<T> orderBy(RefOrder... orders) {
        if (orderBy == null) {
            orderBy = new OrderBy();
            rootBuilder.setOrderBy(orderBy);
        }
        for (RefOrder o : orders) {
            orderBy.addOrder(o);
        }
        return this;
    }

    public RefQuery<T> orderByAsc(SerializableFunction<T, ?> getter) {
        return orderBy(root.get(getter).asc());
    }

    public RefQuery<T> orderByDesc(SerializableFunction<T, ?> getter) {
        return orderBy(root.get(getter).desc());
    }

    public RefQuery<T> orderByAsc(RefPath<?> path) {
        return orderBy(path.asc());
    }

    public RefQuery<T> orderByDesc(RefPath<?> path) {
        return orderBy(path.desc());
    }

    public <X> RefQuery<T> orderBy(EntityRef<X> ref, SerializableFunction<X, ?> getter, boolean ascending) {
        RefPath<?> path = ref.get(getter);
        return orderBy(ascending ? path.asc() : path.desc());
    }

    // ---- Group By & Having ----

    public RefQuery<T> groupBy(RefPath<?>... paths) {
        ensureGroupBy();
        for (RefPath<?> p : paths) {
            groupBy.addGroup(p);
        }
        return this;
    }

    @SafeVarargs
    public final RefQuery<T> groupBy(SerializableFunction<T, ?>... getters) {
        ensureGroupBy();
        for (SerializableFunction<T, ?> getter : getters) {
            groupBy.addGroup(root.get(getter));
        }
        return this;
    }

    public <V> RefCondition<V> having(RefPath<V> path) {
        ensureGroupBy();
        return new RefCondition<>(rootBuilder, path, cond -> {
            if (this.havingCondition == null) {
                this.havingCondition = cond;
            } else {
                this.havingCondition = new AndCondition(this.havingCondition, cond);
            }
            applyHaving();
        });
    }

    private void ensureGroupBy() {
        if (groupBy == null) {
            groupBy = new RefGroupBy();
            rootBuilder.setGroupBy(groupBy);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void applyHaving() {
        if (groupBy instanceof RefGroupBy rgb) {
            rgb.setHavingCondition(havingCondition);
        }
    }

    // ---- Projections ----

    public Query<T> select() {
        return new DefaultQuery<>(rootBuilder, List.of(new ObjectSelector<>(rootBuilder)), entityClass);
    }

    public Query<T> selectDistinct() {
        ObjectSelector<T> rootSelector = new ObjectSelector<>(rootBuilder);
        return new DefaultQuery<>(rootBuilder, List.of(new DistinctSelector<>(rootSelector)), entityClass);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <R> Query<R> select(RefPath<R> path, Class<R> resultType) {
        return new DefaultQuery<>((QueryBuilder) rootBuilder, List.of(path), resultType);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public Query<Object[]> select(RefPath<?>... paths) {
        return new DefaultQuery<>((QueryBuilder) rootBuilder, List.of(paths), Object[].class);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <R> Query<R> selectNew(Class<R> dtoClass, RefPath<?>... args) {
        return new DefaultQuery<>((QueryBuilder) rootBuilder, List.of(new ConstructorSelector<>(dtoClass, List.of(args))), dtoClass);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private <R> Query<R> selectLiteral(R literal, Class<R> type) {
        return new DefaultQuery<>((QueryBuilder) rootBuilder, List.of(new LiteralSelector<>(literal)), type);
    }

    // ---- Convenience Terminal Delegates ----

    public String getQuery() {
        return select().getQuery();
    }

    public Map<String, Object> getParameters() {
        return select().getParameters();
    }

    public String toDebugString() {
        return select().toDebugString();
    }

    public List<T> list(EntityManager em) {
        return select().list(em);
    }

    public List<T> listTwoPhase(EntityManager em) {
        return select().listTwoPhase(em);
    }

    public Optional<T> get(EntityManager em) {
        return select().get(em);
    }

    public long count(EntityManager em) {
        return select().count(em);
    }

    public boolean exists(EntityManager em) {
        return select().exists(em);
    }

    // ---- Internal condition helpers ----

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void addWhereCondition(Condition condition) {
        LogicalCondition<T> lc = new LogicalCondition<>(rootBuilder, condition);
        rootBuilder.setWhereClause(new ConditionBuilder<>(lc, null));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void appendOrCondition(Condition condition) {
        Optional<org.torpedoquery.jpa.OnGoingLogicalCondition> existing = rootBuilder.condition();
        if (existing.isEmpty()) {
            addWhereCondition(condition);
        } else {
            existing.get().or(new LogicalCondition<>(rootBuilder, condition));
        }
    }

    /**
     * Composable predicate scope for building parenthesized {@code and} / {@code or} / {@code not}
     * expressions and join {@code on} clauses without proxies.
     *
     * @param <E> default entity type for method references
     */
    public static final class PredicateScope<E> {
        private final EntityRef<E> defaultRef;
        private Condition current;

        PredicateScope(EntityRef<E> defaultRef) {
            this.defaultRef = defaultRef;
        }

        public <V> RefCondition<V> where(SerializableFunction<E, V> getter) {
            return where(defaultRef.get(getter));
        }

        public <V> RefCondition<V> where(RefPath<V> path) {
            return new RefCondition<>(defaultRef.getQueryBuilder(), path, this::andCondition);
        }

        public <X, V> RefCondition<V> where(EntityRef<X> ref, SerializableFunction<X, V> getter) {
            return where(ref.get(getter));
        }

        public PredicateScope<E> and(Consumer<PredicateScope<E>> group) {
            PredicateScope<E> nested = new PredicateScope<>(defaultRef);
            group.accept(nested);
            if (nested.current != null) {
                andCondition(new GroupingCondition(nested.current));
            }
            return this;
        }

        public PredicateScope<E> or(Consumer<PredicateScope<E>> group) {
            PredicateScope<E> nested = new PredicateScope<>(defaultRef);
            group.accept(nested);
            if (nested.current != null) {
                orCondition(new GroupingCondition(nested.current));
            }
            return this;
        }

        public PredicateScope<E> or(RefPath<?> path, Consumer<RefCondition<Object>> predicate) {
            @SuppressWarnings("unchecked")
            RefCondition<Object> rc = new RefCondition<>(defaultRef.getQueryBuilder(), (RefPath<Object>) path, this::orCondition);
            predicate.accept(rc);
            return this;
        }

        public PredicateScope<E> not(Consumer<PredicateScope<E>> group) {
            PredicateScope<E> nested = new PredicateScope<>(defaultRef);
            group.accept(nested);
            if (nested.current != null) {
                andCondition(new NotCondition(nested.current));
            }
            return this;
        }

        public PredicateScope<E> exists(Query<?> subQuery) {
            andCondition(new ExistsCondition(subQuery, false));
            return this;
        }

        public PredicateScope<E> notExists(Query<?> subQuery) {
            andCondition(new ExistsCondition(subQuery, true));
            return this;
        }

        void andCondition(Condition next) {
            if (current == null) {
                current = next;
            } else {
                current = new AndCondition(current, next);
            }
        }

        void orCondition(Condition next) {
            if (current == null) {
                current = next;
            } else {
                current = new OrCondition(current, next);
            }
        }

        ConditionBuilder<E> build() {
            if (current == null) {
                return null;
            }
            LogicalCondition<E> lc = new LogicalCondition<>(defaultRef.getQueryBuilder(), current);
            return new ConditionBuilder<>(lc, null);
        }

        Condition getCondition() {
            return current;
        }
    }

    // ---- Internal selectors & GroupBy ----

    private static final class RefGroupBy extends GroupBy {
        private static final long serialVersionUID = 1L;
        private final List<Selector<?>> refGroups = new ArrayList<>();
        private Condition refHaving;

        @Override
        public void addGroup(Selector<?> selector) {
            refGroups.add(selector);
        }

        @Override
        public boolean isEmpty() {
            return refGroups.isEmpty();
        }

        void setHavingCondition(Condition refHaving) {
            this.refHaving = refHaving;
        }

        @Override
        public Condition getCondition() {
            return refHaving;
        }

        @Override
        public String createQueryFragment(StringBuilder builder, AtomicInteger incrementor) {
            if (refGroups.isEmpty()) {
                return "";
            }
            for (Selector<?> group : refGroups) {
                if (builder.length() == 0) {
                    builder.append(" group by ").append(group.createQueryFragment(incrementor));
                } else {
                    builder.append(',').append(group.createQueryFragment(incrementor));
                }
            }
            if (refHaving != null) {
                String havingFragment = refHaving.createQueryFragment(incrementor);
                if (havingFragment != null && !havingFragment.isEmpty()) {
                    builder.append(" having ").append(havingFragment);
                }
            }
            return builder.toString();
        }

        @Override
        public List<ValueParameter<?>> getValueParameters() {
            List<ValueParameter<?>> params = new ArrayList<>();
            for (Selector<?> group : refGroups) {
                params.addAll(group.getValueParameters());
            }
            return params;
        }

        @Override
        public void resetAliasesAndParams() {
            for (Selector<?> group : refGroups) {
                group.resetAliasesAndParams();
            }
            if (refHaving != null) {
                refHaving.resetAliasesAndParams();
            }
        }
    }

    private static final class DistinctSelector<R> implements Selector<R> {
        private static final long serialVersionUID = 1L;
        private final Selector<R> delegate;

        DistinctSelector(Selector<R> delegate) {
            this.delegate = delegate;
        }

        @Override
        public String createQueryFragment(AtomicInteger incrementor) {
            return "distinct " + delegate.createQueryFragment(incrementor);
        }

        @Override
        public Parameter<R> generateParameter(R value) {
            return delegate.generateParameter(value);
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

    private static final class ConstructorSelector<R> implements Selector<R> {
        private static final long serialVersionUID = 1L;
        private final Class<R> dtoClass;
        private final List<RefPath<?>> args;

        ConstructorSelector(Class<R> dtoClass, List<RefPath<?>> args) {
            this.dtoClass = dtoClass;
            this.args = new ArrayList<>(args);
        }

        @Override
        public String createQueryFragment(AtomicInteger incrementor) {
            StringBuilder sb = new StringBuilder("new ").append(dtoClass.getName()).append('(');
            for (int i = 0; i < args.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(args.get(i).createQueryFragment(incrementor));
            }
            return sb.append(')').toString();
        }

        @Override
        public Parameter<R> generateParameter(R value) {
            return new ValueParameter<>("dto", value);
        }

        @Override
        public List<ValueParameter<?>> getValueParameters() {
            List<ValueParameter<?>> params = new ArrayList<>();
            for (RefPath<?> arg : args) {
                params.addAll(arg.getValueParameters());
            }
            return params;
        }

        @Override
        public void resetAliasesAndParams() {
            for (RefPath<?> arg : args) {
                arg.resetAliasesAndParams();
            }
        }
    }

    private static final class LiteralSelector<R> implements Selector<R> {
        private static final long serialVersionUID = 1L;
        private final R value;

        LiteralSelector(R value) {
            this.value = value;
        }

        @Override
        public String createQueryFragment(AtomicInteger incrementor) {
            return String.valueOf(value);
        }

        @Override
        public Parameter<R> generateParameter(R val) {
            return new ValueParameter<>("lit", val);
        }

        @Override
        public List<ValueParameter<?>> getValueParameters() {
            return Collections.emptyList();
        }
    }
}
