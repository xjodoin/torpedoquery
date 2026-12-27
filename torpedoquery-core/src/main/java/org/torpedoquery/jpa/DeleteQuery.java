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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Type-safe JPQL bulk {@code DELETE} query builder.
 *
 * @param <T> the target entity type
 */
public class DeleteQuery<T> {

    private final QueryBuilder<T> queryBuilder;
    private boolean allowUnfiltered;

    public DeleteQuery(QueryBuilder<T> queryBuilder) {
        this.queryBuilder = queryBuilder;
    }

    /**
     * Explicitly permits executing this bulk {@code DELETE} without a {@code WHERE} clause.
     *
     * @return this delete query
     */
    public DeleteQuery<T> allowUnfiltered() {
        this.allowUnfiltered = true;
        return this;
    }

    /**
     * Returns {@code true} when this bulk delete has no {@code WHERE} predicate.
     *
     * @return {@code true} if unfiltered
     */
    public boolean isUnfiltered() {
        return queryBuilder.condition().isEmpty()
                && queryBuilder.appendWhereClause(new StringBuilder(), new AtomicInteger()).length() == 0;
    }

    public String getQuery() {
        queryBuilder.resetAliasesAndParams();
        return getQuery(new AtomicInteger());
    }

    public String getQuery(AtomicInteger incrementor) {
        String alias = queryBuilder.getAlias(incrementor);
        StringBuilder sb = new StringBuilder();
        sb.append("delete from ").append(queryBuilder.getEntityName()).append(' ').append(alias);
        sb.append(queryBuilder.appendWhereClause(new StringBuilder(), incrementor));
        return sb.toString().trim();
    }

    public Map<String, Object> getParameters() {
        List<ValueParameter<?>> params = queryBuilder.getValueParameters();
        if (params.stream().anyMatch(p -> p.getName() == null)) {
            getQuery();
            params = queryBuilder.getValueParameters();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (ValueParameter<?> param : params) {
            if (param.getName() != null) {
                map.put(param.getName(), param.getValue());
            }
        }
        return map;
    }

    /**
     * Executes this bulk delete query.
     *
     * @param entityManager the JPA entity manager
     * @return number of entities deleted
     */
    public int execute(EntityManager entityManager) {
        if (isUnfiltered() && !allowUnfiltered) {
            throw new TorpedoQueryException(
                    "Refusing to execute unfiltered bulk DELETE on " + queryBuilder.getEntityName()
                            + ". Add a .where(...) predicate, or call .allowUnfiltered() explicitly if you truly intend to delete every row.");
        }
        try {
            Query query = entityManager.createQuery(getQuery());
            for (ValueParameter<?> param : queryBuilder.getValueParameters()) {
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
