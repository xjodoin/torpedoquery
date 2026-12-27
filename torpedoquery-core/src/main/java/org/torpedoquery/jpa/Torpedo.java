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

import static org.torpedoquery.jpa.internal.TorpedoMagic.getTorpedoMethodHandler;
import static org.torpedoquery.jpa.internal.TorpedoMagic.setQuery;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.conditions.EmptyLogicalCondition;
import org.torpedoquery.jpa.internal.conditions.ExistsCondition;
import org.torpedoquery.jpa.internal.conditions.LogicalCondition;
import org.torpedoquery.jpa.internal.conditions.NotCondition;
import org.torpedoquery.jpa.internal.functions.DynamicInstantiationFunction;
import org.torpedoquery.jpa.internal.handlers.ArrayCallHandler;
import org.torpedoquery.jpa.internal.handlers.GroupingConditionHandler;
import org.torpedoquery.jpa.internal.handlers.InnerJoinHandler;
import org.torpedoquery.jpa.internal.handlers.LeftJoinHandler;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.handlers.RightJoinHandler;
import org.torpedoquery.jpa.internal.handlers.ValueHandler;
import org.torpedoquery.jpa.internal.handlers.WhereClauseHandler;
import org.torpedoquery.jpa.internal.joins.InnerJoinBuilder;
import org.torpedoquery.jpa.internal.joins.LeftJoinBuilder;
import org.torpedoquery.jpa.internal.joins.RightJoinBuilder;
import org.torpedoquery.jpa.internal.query.DefaultQuery;
import org.torpedoquery.jpa.internal.query.DefaultQueryBuilder;
import org.torpedoquery.jpa.internal.query.GroupBy;
import org.torpedoquery.jpa.internal.query.OrderBy;
import org.torpedoquery.jpa.internal.query.TreatedQueryBuilder;
import org.torpedoquery.jpa.internal.utils.DoNothingQueryConfigurator;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;
import org.torpedoquery.jpa.internal.utils.WhereQueryConfigurator;
import org.torpedoquery.jpa.internal.utils.WithQueryConfigurator;
import org.torpedoquery.jpa.ref.RefQuery;

/**
 * Primary fluent entry point for building type-safe Jakarta Persistence 3.2 and
 * Hibernate 7 queries without code generation.
 *
 * <p>Prefer the scoped {@link #query(Class, BiFunction)} API in new code,
 * thread pools, virtual threads, and nested helper methods:</p>
 *
 * <pre>{@code
 * import static org.torpedoquery.jpa.TorpedoFunction.*;
 *
 * List<Book> results = Torpedo.query(Book.class, (s, book) -> {
 *     s.where(book.getTitle()).ilike().any("jpa");
 *     s.orderBy(desc(book.getPublishedDate()).nullsLast());
 *     return s.select(book);
 * }).list(entityManager);
 * }</pre>
 */
public class Torpedo extends TorpedoFunction {

    /**
     * Opens a scoped, leak-free {@link TorpedoSession} for building queries
     * safely on virtual threads, thread pools, or nested calls.
     *
     * @return a new {@link TorpedoSession}
     */
    public static TorpedoSession session() {
        return new TorpedoSession();
    }

    /**
     * Builds a query inside an automatically closed {@link TorpedoSession}.
     *
     * @param entityClass root entity class
     * @param builder     lambda receiving the session and root proxy
     * @param <T>         entity type
     * @param <R>         result type
     * @return the constructed {@link Query}
     */
    public static <T, R> Query<R> query(Class<T> entityClass, BiFunction<TorpedoSession, T, Query<R>> builder) {
        try (TorpedoSession session = new TorpedoSession()) {
            T root = session.from(entityClass);
            return builder.apply(session, root);
        }
    }

    /**
     * Opens a zero-proxy, GraalVM Native Image compatible {@link RefQuery} rooted
     * at {@code entityClass}. Works on {@code final} classes, Java {@code record}s,
     * and Kotlin {@code data class}es without ByteBuddy or Objenesis.
     *
     * @param entityClass root entity class
     * @param <T>         entity type
     * @return new {@link RefQuery}
     */
    public static <T> RefQuery<T> ref(Class<T> entityClass) {
        return RefQuery.from(entityClass);
    }

    // ---- FROM / TREAT ----

    public static <T> T from(Class<T> entityClass) {
        if (entityClass == null) {
            throw new TorpedoQueryException(
                    "Entity class must not be null. Pass a JPA @Entity class such as Torpedo.from(Book.class).");
        }
        if (entityClass.isPrimitive() || entityClass.isArray() || entityClass.isEnum()) {
            throw new TorpedoQueryException(
                    "Cannot build a query root from " + entityClass.getName()
                            + ": expected a non-final JPA @Entity class.");
        }
        if (entityClass.isRecord() || Modifier.isFinal(entityClass.getModifiers())) {
            throw new TorpedoQueryException(
                    "Cannot proxy final class " + entityClass.getName()
                            + ". JPA/Hibernate @Entity classes must be non-final "
                            + "(in Kotlin, enable the kotlin-jpa / all-open compiler plugin). "
                            + "For final @Embeddable classes or Java records, navigate properties with "
                            + "path(entity, Entity::getEmbeddable, Embeddable::field) or stringPath(...).");
        }
        DefaultQueryBuilder<T> queryBuilder = new DefaultQueryBuilder<>(entityClass);
        TorpedoMethodHandler handler = new TorpedoMethodHandler(queryBuilder);
        T from = TorpedoMagic.getProxyfactoryfactory().createEntityProxy(handler, entityClass);
        handler.addQueryBuilder(from, queryBuilder);
        setQuery((TorpedoProxy) from);
        return from;
    }

    /**
     * Downcasts a polymorphic entity proxy using standard JPA 3.2
     * {@code treat(alias as SubclassEntityName)}.
     * Prefer {@link #treat(Object, Class)} in new code.
     *
     * @param toExtend the base entity proxy
     * @param subclass the target subtype
     * @param <T>      base entity type
     * @param <E>      subtype
     * @return treated proxy
     */
    public static <T, E extends T> E extend(T toExtend, Class<E> subclass) {
        return treat(toExtend, subclass);
    }

    /**
     * Downcasts a polymorphic entity proxy using standard JPA 3.2
     * {@code treat(alias as SubclassEntityName)}.
     *
     * @param toTreat  the base entity proxy
     * @param subclass the target subtype
     * @param <T>      base entity type
     * @param <E>      subtype
     * @return treated proxy
     */
    public static <T, E extends T> E treat(T toTreat, Class<E> subclass) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toTreat);
        E proxy = TorpedoMagic.getProxyfactoryfactory().createProxy(handler, TorpedoProxy.class, subclass);
        QueryBuilder<?> baseBuilder = handler.getQueryBuilder(toTreat);
        handler.addQueryBuilder(proxy, new TreatedQueryBuilder<>(baseBuilder, subclass));
        return proxy;
    }

    // ---- SELECT / SELECT NEW ----

    @SuppressWarnings("unchecked")
    public static <T> Query<T> select(Function<T> value) {
        Class<T> resultType = (value instanceof DynamicInstantiationFunction<T> dyn) ? dyn.getTargetType() : null;
        return (Query<T>) selectWithType(resultType, value);
    }

    @SuppressWarnings("unchecked")
    public static <T> Query<T> select(T value) {
        Class<T> resultType = null;
        if (value instanceof TorpedoProxy proxy) {
            QueryBuilder<?> qb = proxy.getTorpedoMethodHandler().getQueryBuilder(proxy);
            if (qb != null) {
                resultType = (Class<T>) qb.getEntityClass();
            }
        }
        return (Query<T>) selectWithType(resultType, value);
    }

    public static Query<Object[]> select(Object... values) {
        return selectWithType(values.length > 1 ? Object[].class : null, values);
    }

    /**
     * Record- and DTO-friendly constructor projection:
     * {@code selectNew(BookSummary.class, book.getId(), book.getTitle())}.
     * Avoids allocating dummy DTO instances and works with Java {@code record}
     * compact constructors that validate non-null components.
     *
     * @param dtoClass target DTO or record class
     * @param values   constructor argument expressions
     * @param <R>      projected type
     * @return typed query returning instances of {@code dtoClass}
     */
    @SuppressWarnings("unchecked")
    public static <R> Query<R> selectNew(Class<R> dtoClass, Object... values) {
        TorpedoMethodHandler methodHandler = findMethodHandler(values);
        if (methodHandler == null) {
            throw new TorpedoQueryException(
                    "Unable to find an active TorpedoQuery root proxy. Start the query with "
                            + "Torpedo.query(Entity.class, (s, root) -> ...) or Torpedo.from(Entity.class), "
                            + "and pass the proxy (or a getter/Function derived from it) into select/where.");
        }
        DynamicInstantiationFunction<R> dyn = new DynamicInstantiationFunction<>(dtoClass);
        methodHandler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (proxy, queryBuilder, selector) -> {
                    dyn.setQuery(proxy);
                    dyn.addSelector(selector);
                    return null;
                },
                values));
        return new DefaultQuery<>(methodHandler.getRoot(), List.of(dyn), dtoClass);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> Query<T> selectWithType(Class<T> resultType, Object... values) {
        TorpedoMethodHandler methodHandler = findMethodHandler(values);
        if (methodHandler == null) {
            throw new TorpedoQueryException(
                    "Unable to find an active TorpedoQuery root proxy. Start the query with "
                            + "Torpedo.query(Entity.class, (s, root) -> ...) or Torpedo.from(Entity.class), "
                            + "and pass the proxy (or a getter/Function derived from it) into select/where.");
        }
        final QueryBuilder root = methodHandler.getRoot();
        List<Selector> selectors = new ArrayList<>();

        methodHandler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (query, queryBuilder, selector) -> {
                    selectors.add(selector);
                    return null;
                },
                values));

        return new DefaultQuery<>(root, selectors, resultType);
    }

    private static TorpedoMethodHandler findMethodHandler(Object[] values) {
        TorpedoMethodHandler methodHandler = getTorpedoMethodHandler();
        for (Object param : values) {
            if (param instanceof Function<?> fn && !(param instanceof Query<?>)) {
                if (fn.getProxy() instanceof TorpedoProxy proxy) {
                    methodHandler = proxy.getTorpedoMethodHandler();
                }
            } else if (param instanceof TorpedoProxy proxy) {
                methodHandler = proxy.getTorpedoMethodHandler();
            }
        }
        return methodHandler;
    }

    // ---- INNER JOIN / INNER JOIN FETCH ----

    public static <T> T innerJoin(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler));
    }

    public static <T, E extends T> E innerJoin(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType));
    }

    public static <T> T innerJoin(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler));
    }

    public static <T, E extends T> E innerJoin(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType));
    }

    public static <T> T innerJoin(Map<?, T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler));
    }

    public static <T, E extends T> E innerJoin(Map<?, T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType));
    }

    public static <T> JoinBuilder<T> innerJoin(Class<T> toJoin) {
        return new InnerJoinBuilder<>(toJoin, getTorpedoMethodHandler());
    }

    public static <T> T innerJoinFetch(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E innerJoinFetch(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType, true));
    }

    public static <T> T innerJoinFetch(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E innerJoinFetch(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType, true));
    }

    public static <T> T innerJoinFetch(Map<?, T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E innerJoinFetch(Map<?, T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new InnerJoinHandler<>(handler, realType, true));
    }

    // ---- LEFT JOIN / LEFT JOIN FETCH ----

    public static <T> JoinBuilder<T> leftJoin(Class<T> toJoin) {
        return new LeftJoinBuilder<>(toJoin, getTorpedoMethodHandler());
    }

    public static <T> T leftJoin(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler));
    }

    public static <T, E extends T> E leftJoin(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType));
    }

    public static <T> T leftJoin(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler));
    }

    public static <T, E extends T> E leftJoin(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType));
    }

    public static <T> T leftJoin(Map<?, T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler));
    }

    public static <T, E extends T> E leftJoin(Map<?, T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType));
    }

    public static <T> T leftJoinFetch(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E leftJoinFetch(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType, true));
    }

    public static <T> T leftJoinFetch(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E leftJoinFetch(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType, true));
    }

    public static <T> T leftJoinFetch(Map<?, T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E leftJoinFetch(Map<?, T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new LeftJoinHandler<>(handler, realType, true));
    }

    // ---- RIGHT JOIN / RIGHT JOIN FETCH ----

    public static <T> JoinBuilder<T> rightJoin(Class<T> toJoin) {
        return new RightJoinBuilder<>(toJoin, getTorpedoMethodHandler());
    }

    public static <T> T rightJoin(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler));
    }

    public static <T, E extends T> E rightJoin(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, realType));
    }

    public static <T> T rightJoin(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler));
    }

    public static <T, E extends T> E rightJoin(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, realType));
    }

    public static <T> T rightJoin(Map<?, T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler));
    }

    public static <T, E extends T> E rightJoin(Map<?, T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, realType));
    }

    public static <T> T rightJoinFetch(T toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E rightJoinFetch(T toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, realType, true));
    }

    public static <T> T rightJoinFetch(Collection<T> toJoin) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, true));
    }

    public static <T, E extends T> E rightJoinFetch(Collection<T> toJoin, Class<E> realType) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(toJoin);
        return handler.handle(new RightJoinHandler<>(handler, realType, true));
    }

    // ---- WHERE ----

    public static <T> ValueOnGoingCondition<T> where(T object) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(object);
        return handler.handle(new WhereClauseHandler<>(object));
    }

    public static <T> OnGoingLogicalCondition where(OnGoingLogicalCondition condition) {
        return getTorpedoMethodHandler(condition)
                .handle(new GroupingConditionHandler<>(new WhereQueryConfigurator<>(), (Condition) condition));
    }

    public static <V, T extends Comparable<V>> OnGoingComparableCondition<V> where(T object) {
        return getTorpedoMethodHandler(object).handle(new WhereClauseHandler<>(object));
    }

    public static OnGoingStringCondition<String> where(String object) {
        return getTorpedoMethodHandler().handle(new WhereClauseHandler<>(object));
    }

    public static OnGoingStringCondition<String> where(Function<String> function) {
        return getTorpedoMethodHandler(function).handle(new WhereClauseHandler<>(function));
    }

    public static <T> OnGoingCollectionCondition<T> where(Collection<T> object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new WhereQueryConfigurator<>()));
    }

    public static <T> OnGoingComparableCondition<T> where(ComparableFunction<T> object) {
        return getTorpedoMethodHandler(object).handle(new WhereClauseHandler<>(object));
    }

    // ---- EXISTS / NOT EXISTS / NOT ----

    public static OnGoingLogicalCondition exists(Query<?> subQuery) {
        return attachRootCondition(getTorpedoMethodHandler(), new ExistsCondition(subQuery, false));
    }

    public static OnGoingLogicalCondition notExists(Query<?> subQuery) {
        return attachRootCondition(getTorpedoMethodHandler(), new ExistsCondition(subQuery, true));
    }

    /**
     * Correlated {@code exists} attached explicitly to {@code owner}'s query
     * (use when the subquery was built with {@code from(...)} after {@code owner}).
     */
    public static OnGoingLogicalCondition exists(Object owner, Query<?> subQuery) {
        return attachRootCondition(getTorpedoMethodHandler(owner), new ExistsCondition(subQuery, false));
    }

    /**
     * Correlated {@code not exists} attached explicitly to {@code owner}'s query.
     */
    public static OnGoingLogicalCondition notExists(Object owner, Query<?> subQuery) {
        return attachRootCondition(getTorpedoMethodHandler(owner), new ExistsCondition(subQuery, true));
    }

    public static OnGoingLogicalCondition conditionExists(Query<?> subQuery) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        QueryBuilder<?> root = handler != null ? handler.getRoot() : null;
        return new LogicalCondition<>(root, new ExistsCondition(subQuery, false));
    }

    public static OnGoingLogicalCondition conditionNotExists(Query<?> subQuery) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        QueryBuilder<?> root = handler != null ? handler.getRoot() : null;
        return new LogicalCondition<>(root, new ExistsCondition(subQuery, true));
    }

    /**
     * Unary logical negation: {@code not ( <condition> )}.
     */
    public static OnGoingLogicalCondition not(OnGoingLogicalCondition condition) {
        Condition inner = (Condition) condition;
        return new LogicalCondition<>(inner.getBuilder(), new NotCondition(inner));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static OnGoingLogicalCondition attachRootCondition(TorpedoMethodHandler handler, Condition condition) {
        if (handler == null) {
            throw new TorpedoQueryException(
                    "Unable to find an active TorpedoQuery root proxy. Start the query with "
                            + "Torpedo.query(Entity.class, (s, root) -> ...) or Torpedo.from(Entity.class), "
                            + "and pass the proxy (or a getter/Function derived from it) into select/where.");
        }
        QueryBuilder root = handler.getRoot();
        LogicalCondition logical = new LogicalCondition(root, condition);
        root.setWhereClause(new ConditionBuilder(logical, null));
        return logical;
    }

    /**
     * Joins a {@code @ElementCollection} or entity {@code Map} association
     * (supports {@code final} key/value types like {@code Map<String, String>}).
     */
    public static <K, V> MapJoin<K, V> joinMap(Map<K, V> map) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(map);
        return handler.handle((proxyQueryBuilders, methodCalls) -> {
            org.torpedoquery.jpa.internal.MethodCall call = methodCalls.pollFirst();
            QueryBuilder<?> parent = proxyQueryBuilders.get(call.getProxy());
            String fieldName = org.torpedoquery.jpa.internal.utils.FieldUtils.getFieldName(call.getMethod());
            DefaultQueryBuilder<Object> joinQb = new DefaultQueryBuilder<>(java.util.Map.Entry.class);
            parent.addJoin(new org.torpedoquery.jpa.internal.joins.InnerJoin(joinQb, fieldName));
            MapJoin<K, V> handle = new MapJoin<>(handler, joinQb);
            handler.addQueryBuilder(handle, joinQb);
            return handle;
        });
    }

    // ---- WITH / ON (join restriction, emits standard JPQL "on") ----

    public static <T> ValueOnGoingCondition<T> with(T object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new WithQueryConfigurator<>()));
    }

    public static <V, T extends Comparable<V>> OnGoingComparableCondition<V> with(T object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new WithQueryConfigurator<>()));
    }

    public static OnGoingStringCondition<String> with(String object) {
        return getTorpedoMethodHandler().handle(new WhereClauseHandler<>(object, new WithQueryConfigurator<>()));
    }

    public static <T> OnGoingCollectionCondition<T> with(Collection<T> object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new WithQueryConfigurator<>()));
    }

    public static <T> OnGoingLogicalCondition with(OnGoingLogicalCondition condition) {
        return getTorpedoMethodHandler(condition)
                .handle(new GroupingConditionHandler<>(new WithQueryConfigurator<>(), (Condition) condition));
    }

    // ---- CONDITION ----

    public static <T> ValueOnGoingCondition<T> condition(T object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static <V, T extends Comparable<V>> OnGoingComparableCondition<V> condition(T object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static <V, T extends Comparable<V>> OnGoingComparableCondition<V> condition(ComparableFunction<T> object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static OnGoingStringCondition<String> condition(String object) {
        return getTorpedoMethodHandler()
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static OnGoingStringCondition<String> condition(Function<String> object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static <T> OnGoingCollectionCondition<T> condition(Collection<T> object) {
        return getTorpedoMethodHandler(object)
                .handle(new WhereClauseHandler<>(object, new DoNothingQueryConfigurator<>()));
    }

    public static <T> OnGoingLogicalCondition condition(OnGoingLogicalCondition condition) {
        return getTorpedoMethodHandler(condition)
                .handle(new GroupingConditionHandler<>(new DoNothingQueryConfigurator<>(), (Condition) condition));
    }

    public static OnGoingLogicalCondition condition() {
        return new EmptyLogicalCondition();
    }

    // ---- AND / OR combinators (never return null on empty iterables) ----

    public static OnGoingLogicalCondition and(OnGoingLogicalCondition... conditions) {
        return and(Arrays.asList(conditions));
    }

    public static OnGoingLogicalCondition and(Iterable<OnGoingLogicalCondition> conditions) {
        OnGoingLogicalCondition andCondition = null;
        for (OnGoingLogicalCondition cond : conditions) {
            if (cond == null) {
                continue;
            }
            if (andCondition == null) {
                andCondition = condition(cond);
            } else {
                andCondition.and(cond);
            }
        }
        return andCondition != null ? andCondition : condition();
    }

    public static OnGoingLogicalCondition or(OnGoingLogicalCondition... conditions) {
        return or(Arrays.asList(conditions));
    }

    public static OnGoingLogicalCondition or(Iterable<OnGoingLogicalCondition> conditions) {
        OnGoingLogicalCondition orCondition = null;
        for (OnGoingLogicalCondition cond : conditions) {
            if (cond == null) {
                continue;
            }
            if (orCondition == null) {
                orCondition = condition(cond);
            } else {
                orCondition.or(cond);
            }
        }
        return orCondition != null ? orCondition : condition();
    }

    // ---- Dynamic null-safe filtering helpers ----

    public static void when(boolean condition, Runnable action) {
        if (condition) {
            action.run();
        }
    }

    public static <V> void ifPresent(V value, Consumer<V> action) {
        if (value != null) {
            action.accept(value);
        }
    }

    public static <V> void ifPresent(Optional<V> value, Consumer<V> action) {
        value.ifPresent(action);
    }

    // ---- GROUP BY / ORDER BY ----

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static OnGoingGroupByCondition groupBy(Object... values) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        final QueryBuilder root = handler.getRoot();
        final GroupBy groupBy = new GroupBy();

        handler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (proxy, queryBuilder, selector) -> {
                    groupBy.addGroup(selector);
                    return null;
                },
                values));

        root.setGroupBy(groupBy);
        return groupBy;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void orderBy(Object... values) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        final QueryBuilder root = handler.getRoot();
        final OrderBy orderBy = new OrderBy();

        handler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (proxy, queryBuilder, selector) -> {
                    orderBy.addOrder(selector);
                    return null;
                },
                values));

        root.setOrderBy(orderBy);
    }

    // ---- Bulk UPDATE / DELETE ----

    @SuppressWarnings("unchecked")
    public static <T> UpdateQuery<T> update(T proxy) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(proxy);
        QueryBuilder<T> qb = (QueryBuilder<T>) handler.getQueryBuilder(proxy);
        return new UpdateQuery<>(qb, handler);
    }

    @SuppressWarnings("unchecked")
    public static <T> DeleteQuery<T> delete(T proxy) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(proxy);
        QueryBuilder<T> qb = (QueryBuilder<T>) handler.getQueryBuilder(proxy);
        return new DeleteQuery<>(qb);
    }

    // ---- Method-reference path navigation (for @Embeddable records & final types) ----

    /**
     * Navigates a property path using serializable method references, allowing
     * querying of {@code @Embeddable} Java {@code record}s and {@code final}
     * classes without proxying them.
     *
     * @param entity entity proxy
     * @param getter property method reference (e.g., {@code Author::getAddress})
     * @param <T>    entity type
     * @param <R>    property type
     * @return comparable function representing the path
     */
    public static <T, R> ComparableFunction<R> path(T entity, SerializableFunction<T, R> getter) {
        return createPathFunction(entity, getter.resolvePropertyName());
    }

    /**
     * Navigates a two-hop property path using serializable method references
     * (e.g., {@code path(author, Author::getAddress, AddressRecord::city)}).
     */
    public static <T, U, R> ComparableFunction<R> path(T entity,
                                                       SerializableFunction<T, U> first,
                                                       SerializableFunction<U, R> second) {
        String fullPath = first.resolvePropertyName() + "." + second.resolvePropertyName();
        return createPathFunction(entity, fullPath);
    }

    /**
     * Navigates a three-hop property path using serializable method references.
     */
    public static <T, U, V, R> ComparableFunction<R> path(T entity,
                                                          SerializableFunction<T, U> first,
                                                          SerializableFunction<U, V> second,
                                                          SerializableFunction<V, R> third) {
        String fullPath = first.resolvePropertyName() + "." + second.resolvePropertyName() + "." + third.resolvePropertyName();
        return createPathFunction(entity, fullPath);
    }

    /**
     * Navigates a {@link String} property path using serializable method references
     * (supports {@code like()}, {@code ilike()}, and {@code eqIgnoreCase()} cleanly
     * without overload ambiguity).
     */
    public static <T> Function<String> stringPath(T entity, SerializableFunction<T, String> getter) {
        return createPathFunction(entity, getter.resolvePropertyName());
    }

    /**
     * Navigates a two-hop {@link String} property path using serializable method references.
     */
    public static <T, U> Function<String> stringPath(T entity,
                                                     SerializableFunction<T, U> first,
                                                     SerializableFunction<U, String> second) {
        return createPathFunction(entity, first.resolvePropertyName() + "." + second.resolvePropertyName());
    }

    /**
     * Navigates a three-hop {@link String} property path using serializable method references.
     */
    public static <T, U, V> Function<String> stringPath(T entity,
                                                        SerializableFunction<T, U> first,
                                                        SerializableFunction<U, V> second,
                                                        SerializableFunction<V, String> third) {
        return createPathFunction(entity,
                first.resolvePropertyName() + "." + second.resolvePropertyName() + "." + third.resolvePropertyName());
    }

    private static <R> ComparableFunction<R> createPathFunction(Object entity, String propertyPath) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler(entity);
        TorpedoProxy proxy = (entity instanceof TorpedoProxy tp) ? tp : TorpedoMagic.getQuery();
        QueryBuilder<?> qb = handler.getQueryBuilder(proxy);
        String paramName = propertyPath.contains(".")
                ? propertyPath.substring(propertyPath.lastIndexOf('.') + 1)
                : propertyPath;

        return new ComparableFunction<>() {
            private static final long serialVersionUID = 1L;

            @Override
            public Object getProxy() {
                return proxy;
            }

            @Override
            public String createQueryFragment(AtomicInteger incrementor) {
                return qb.getAlias(incrementor) + "." + propertyPath;
            }

            @Override
            public Parameter<R> generateParameter(R value) {
                return handler.handle(new ParameterQueryHandler<>(paramName, value));
            }
        };
    }

    // ---- Dynamic instantiation parameter marker ----

    public static <T> T param(T param) {
        getTorpedoMethodHandler().addParam(param);
        return param;
    }
}
