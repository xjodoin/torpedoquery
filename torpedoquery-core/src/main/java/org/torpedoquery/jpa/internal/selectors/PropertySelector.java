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
package org.torpedoquery.jpa.internal.selectors;

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.SelectorParameter;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Zero-proxy {@link Selector} backed directly by a {@link QueryBuilder} and a
 * JPQL property path (e.g. {@code "title"} or {@code "address.city"}).
 * Does not touch {@code TorpedoMagic} or require ByteBuddy proxies.
 *
 * @param <T> property value type
 */
public class PropertySelector<T> implements Selector<T>, ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final QueryBuilder<?> queryBuilder;
    private final String propertyPath;

    public PropertySelector(QueryBuilder<?> queryBuilder, String propertyPath) {
        if (queryBuilder == null) {
            throw new IllegalArgumentException("queryBuilder must not be null");
        }
        if (propertyPath == null || propertyPath.isBlank()) {
            throw new IllegalArgumentException("propertyPath must not be blank");
        }
        this.queryBuilder = queryBuilder;
        this.propertyPath = propertyPath;
    }

    public QueryBuilder<?> getQueryBuilder() {
        return queryBuilder;
    }

    public String getPropertyPath() {
        return propertyPath;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return queryBuilder.getAlias(incrementor) + "." + propertyPath;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Parameter<T> generateParameter(T value) {
        if (value instanceof Selector<?> selector) {
            return (Parameter<T>) new SelectorParameter<>(selector);
        }
        String paramName = propertyPath.contains(".")
                ? propertyPath.substring(propertyPath.lastIndexOf('.') + 1)
                : propertyPath;
        return new ValueParameter<>(paramName, value);
    }

    @Override
    public Object getProxy() {
        return null;
    }
}
