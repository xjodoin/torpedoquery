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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.handlers.ArrayCallHandler;
import org.torpedoquery.jpa.internal.handlers.ValueHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Type-safe JPQL bulk {@code UPDATE} query builder.
 *
 * @param <T> the target entity type
 */
public class UpdateQuery<T> {

    private static final class Assignment {
        private final Selector<?> target;
        private final Selector<?> exprValue;
        private final ValueParameter<?> literalParam;

        Assignment(Selector<?> target, Selector<?> exprValue, ValueParameter<?> literalParam) {
            this.target = target;
            this.exprValue = exprValue;
            this.literalParam = literalParam;
        }
    }

    private final QueryBuilder<T> queryBuilder;
    private final TorpedoMethodHandler methodHandler;
    private final List<Assignment> assignments = new ArrayList<>();
    private boolean allowUnfiltered;

    public UpdateQuery(QueryBuilder<T> queryBuilder, TorpedoMethodHandler methodHandler) {
        this.queryBuilder = queryBuilder;
        this.methodHandler = methodHandler;
    }

    /**
     * Explicitly permits executing this bulk {@code UPDATE} without a {@code WHERE} clause.
     *
     * @return this update query
     */
    public UpdateQuery<T> allowUnfiltered() {
        this.allowUnfiltered = true;
        return this;
    }

    /**
     * Returns {@code true} when this bulk update has no {@code WHERE} predicate.
     *
     * @return {@code true} if unfiltered
     */
    public boolean isUnfiltered() {
        return queryBuilder.condition().isEmpty()
                && queryBuilder.appendWhereClause(new StringBuilder(), new AtomicInteger()).length() == 0;
    }

    /**
     * Adds an assignment {@code set field = :value}.
     *
     * @param field proxy getter call identifying the target attribute
     * @param value new value to assign (may be {@code null} or a {@link Function})
     * @param <V>   attribute type
     * @return this update query
     */
    public <V> UpdateQuery<T> set(V field, V value) {
        Selector<?> target = captureSelector(field);
        if (value instanceof Function<?> fn) {
            assignments.add(new Assignment(target, fn, null));
        } else {
            ValueParameter<V> param = new ValueParameter<>("set", value);
            assignments.add(new Assignment(target, null, param));
        }
        return this;
    }

    /**
     * Adds an assignment {@code set field = <expression>}.
     *
     * @param field    proxy getter call identifying the target attribute
     * @param function expression function to assign
     * @param <V>      attribute type
     * @return this update query
     */
    public <V> UpdateQuery<T> set(V field, Function<V> function) {
        Selector<?> target = captureSelector(field);
        assignments.add(new Assignment(target, function, null));
        return this;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Selector<?> captureSelector(Object field) {
        Selector<?>[] holder = new Selector<?>[1];
        methodHandler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (proxy, qb, selector) -> {
                    holder[0] = selector;
                    return null;
                },
                new Object[]{field}));
        return holder[0];
    }

    public String getQuery() {
        resetAliasesAndParams();
        return getQuery(new AtomicInteger());
    }

    public String getQuery(AtomicInteger incrementor) {
        String alias = queryBuilder.getAlias(incrementor);
        StringBuilder sb = new StringBuilder();
        sb.append("update ").append(queryBuilder.getEntityName()).append(' ').append(alias).append(" set ");
        for (int i = 0; i < assignments.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            Assignment a = assignments.get(i);
            sb.append(a.target.createQueryFragment(incrementor)).append(" = ");
            if (a.exprValue != null) {
                sb.append(a.exprValue.createQueryFragment(incrementor));
            } else {
                sb.append(a.literalParam.generate(incrementor));
            }
        }
        sb.append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor));
        return sb.toString().trim();
    }

    public Map<String, Object> getParameters() {
        List<ValueParameter<?>> params = getValueParameters();
        if (params.stream().anyMatch(p -> p.getName() == null)) {
            getQuery();
            params = getValueParameters();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (ValueParameter<?> param : params) {
            if (param.getName() != null) {
                map.put(param.getName(), param.getValue());
            }
        }
        return map;
    }

    private List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        for (Assignment a : assignments) {
            if (a.exprValue != null) {
                params.addAll(a.exprValue.getValueParameters());
            } else if (a.literalParam != null) {
                params.add(a.literalParam);
            }
        }
        params.addAll(queryBuilder.getValueParameters());
        return params;
    }

    private void resetAliasesAndParams() {
        queryBuilder.resetAliasesAndParams();
        for (Assignment a : assignments) {
            a.target.resetAliasesAndParams();
            if (a.exprValue != null) {
                a.exprValue.resetAliasesAndParams();
            }
            if (a.literalParam != null) {
                a.literalParam.resetName();
            }
        }
    }

    /**
     * Executes this bulk update query.
     *
     * @param entityManager the JPA entity manager
     * @return number of entities updated
     */
    public int execute(EntityManager entityManager) {
        if (isUnfiltered() && !allowUnfiltered) {
            throw new TorpedoQueryException(
                    "Refusing to execute unfiltered bulk UPDATE on " + queryBuilder.getEntityName()
                            + ". Add a .where(...) predicate, or call .allowUnfiltered() explicitly if you truly intend to update every row.");
        }
        try {
            Query query = entityManager.createQuery(getQuery());
            for (ValueParameter<?> param : getValueParameters()) {
                if (param.getName() != null) {
                    query.setParameter(param.getName(), param.getValue());
                }
            }
            return query.executeUpdate();
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }
}
