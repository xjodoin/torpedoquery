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
import org.torpedoquery.jpa.SerializableFunction;
import org.torpedoquery.jpa.internal.conditions.ConditionBuilder;
import org.torpedoquery.jpa.internal.joins.InnerJoin;
import org.torpedoquery.jpa.internal.joins.LeftJoin;
import org.torpedoquery.jpa.internal.joins.RightJoin;
import org.torpedoquery.jpa.internal.query.DefaultQueryBuilder;

/**
 * Zero-proxy entity handle representing a root entity or joined association in a
 * {@link RefQuery}. Works on {@code final} classes, Java {@code record}s, and
 * Kotlin {@code data class}es without ByteBuddy or Objenesis.
 *
 * @param <E> entity type represented by this handle
 */
public final class EntityRef<E> {

    private final Class<E> entityClass;
    private final QueryBuilder<E> queryBuilder;

    EntityRef(Class<E> entityClass, QueryBuilder<E> queryBuilder) {
        this.entityClass = entityClass;
        this.queryBuilder = queryBuilder;
    }

    public Class<E> getEntityClass() {
        return entityClass;
    }

    public QueryBuilder<E> getQueryBuilder() {
        return queryBuilder;
    }

    /**
     * Returns a typed {@link RefPath} for the given getter method reference.
     *
     * @param getter entity getter reference
     * @param <V>    property value type
     * @return typed property path
     */
    public <V> RefPath<V> get(SerializableFunction<E, V> getter) {
        return RefPath.property(queryBuilder, getter.resolvePropertyName());
    }

    /**
     * Returns a typed {@link RefPath} for the given property path name.
     *
     * @param propertyPath JPQL attribute path relative to this entity (e.g. {@code "title"} or {@code "address.city"})
     * @param <V>          property value type
     * @return typed property path
     */
    public <V> RefPath<V> path(String propertyPath) {
        return RefPath.property(queryBuilder, propertyPath);
    }

    // ---- Single-valued joins (method reference) ----

    public <C> EntityRef<C> innerJoin(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.INNER, false, false);
    }

    public <C> EntityRef<C> innerJoinFetch(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.INNER, true, false);
    }

    public <C> EntityRef<C> leftJoin(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.LEFT, false, false);
    }

    public <C> EntityRef<C> leftJoinFetch(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.LEFT, true, false);
    }

    public <C> EntityRef<C> rightJoin(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.RIGHT, false, false);
    }

    public <C> EntityRef<C> rightJoinFetch(SerializableFunction<E, C> getter, Class<C> targetType) {
        return addJoin(getter.resolvePropertyName(), targetType, JoinKind.RIGHT, true, false);
    }

    // ---- Collection joins (method reference) ----

    public <C> EntityRef<C> innerJoinCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.INNER, false, true);
    }

    public <C> EntityRef<C> innerJoinFetchCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.INNER, true, true);
    }

    public <C> EntityRef<C> leftJoinCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.LEFT, false, true);
    }

    public <C> EntityRef<C> leftJoinFetchCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.LEFT, true, true);
    }

    public <C> EntityRef<C> rightJoinCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.RIGHT, false, true);
    }

    public <C> EntityRef<C> rightJoinFetchCollection(SerializableFunction<E, ? extends Collection<C>> getter, Class<C> elementType) {
        return addJoin(getter.resolvePropertyName(), elementType, JoinKind.RIGHT, true, true);
    }

    // ---- Property-name joins (used by Kotlin DSL & dynamic builders) ----

    public <C> EntityRef<C> innerJoin(String propertyName, Class<C> targetType, boolean fetch, boolean collectionJoin) {
        return addJoin(propertyName, targetType, JoinKind.INNER, fetch, collectionJoin);
    }

    public <C> EntityRef<C> leftJoin(String propertyName, Class<C> targetType, boolean fetch, boolean collectionJoin) {
        return addJoin(propertyName, targetType, JoinKind.LEFT, fetch, collectionJoin);
    }

    public <C> EntityRef<C> rightJoin(String propertyName, Class<C> targetType, boolean fetch, boolean collectionJoin) {
        return addJoin(propertyName, targetType, JoinKind.RIGHT, fetch, collectionJoin);
    }

    /**
     * Attaches an {@code on} predicate to this joined entity.
     *
     * @param predicateBuilder lambda adding join {@code on} conditions
     * @return this entity ref
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public EntityRef<E> on(Consumer<RefQuery.PredicateScope<E>> predicateBuilder) {
        RefQuery.PredicateScope<E> scope = new RefQuery.PredicateScope<>(this);
        predicateBuilder.accept(scope);
        ConditionBuilder<E> built = scope.build();
        if (built != null) {
            queryBuilder.setWithClause(built);
        }
        return this;
    }

    private enum JoinKind {
        INNER, LEFT, RIGHT
    }

    private <C> EntityRef<C> addJoin(String propertyName, Class<C> targetType, JoinKind kind, boolean fetch, boolean collectionJoin) {
        DefaultQueryBuilder<C> childBuilder = new DefaultQueryBuilder<>(targetType);
        switch (kind) {
            case INNER -> queryBuilder.addJoin(new InnerJoin(childBuilder, propertyName, fetch, collectionJoin));
            case LEFT -> queryBuilder.addJoin(new LeftJoin(childBuilder, propertyName, fetch, collectionJoin));
            case RIGHT -> queryBuilder.addJoin(new RightJoin(childBuilder, propertyName, fetch, collectionJoin));
        }
        return new EntityRef<>(targetType, childBuilder);
    }
}
