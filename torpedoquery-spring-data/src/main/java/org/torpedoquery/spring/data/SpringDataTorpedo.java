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
package org.torpedoquery.spring.data;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.OrderBy;

/**
 * Spring Data JPA 4 adapter bridging TorpedoQuery {@link Query} instances with
 * {@link Pageable}, {@link Sort}, {@link Page}, and {@link Slice}.
 */
public final class SpringDataTorpedo {

    private SpringDataTorpedo() {
    }

    /**
     * Executes a paginated {@link Page} query, using
     * {@link PageableExecutionUtils#getPage(List, Pageable, java.util.function.LongSupplier)}
     * to skip the {@code COUNT} query when the total is already known from the page size.
     */
    public static <T> Page<T> findPage(Query<T> query, EntityManager entityManager, Pageable pageable) {
        return findPage(query, entityManager, pageable, Map.of());
    }

    /**
     * Executes a paginated {@link Page} query with explicit sort-property-to-expression
     * mappings (for example, sorting on joined entity properties).
     */
    public static <T> Page<T> findPage(Query<T> query,
                                       EntityManager entityManager,
                                       Pageable pageable,
                                       Map<String, String> sortPropertyMappings) {
        return findPage(query, entityManager, pageable,
                prop -> sortPropertyMappings.get(prop));
    }

    /**
     * Executes a paginated {@link Page} query with a custom sort-property resolver.
     */
    public static <T> Page<T> findPage(Query<T> query,
                                       EntityManager entityManager,
                                       Pageable pageable,
                                       Function<String, String> sortPropertyResolver) {
        if (pageable.isPaged()) {
            query.setFirstResult(Math.toIntExact(pageable.getOffset()));
            query.setMaxResults(pageable.getPageSize());
        }
        applySort(query, pageable.getSort(), sortPropertyResolver);
        List<T> content = query.list(entityManager);
        return PageableExecutionUtils.getPage(content, pageable, () -> query.count(entityManager));
    }

    /**
     * Executes a {@link Slice} query by fetching {@code pageSize + 1} rows
     * without issuing a {@code COUNT} query.
     */
    public static <T> Slice<T> findSlice(Query<T> query, EntityManager entityManager, Pageable pageable) {
        return findSlice(query, entityManager, pageable, Map.of());
    }

    /**
     * Executes a {@link Slice} query with explicit sort-property mappings.
     */
    public static <T> Slice<T> findSlice(Query<T> query,
                                         EntityManager entityManager,
                                         Pageable pageable,
                                         Map<String, String> sortPropertyMappings) {
        if (!pageable.isPaged()) {
            applySort(query, pageable.getSort(), sortPropertyMappings::get);
            return new SliceImpl<>(query.list(entityManager), pageable, false);
        }
        int pageSize = pageable.getPageSize();
        query.setFirstResult(Math.toIntExact(pageable.getOffset()));
        query.setMaxResults(pageSize + 1);
        applySort(query, pageable.getSort(), sortPropertyMappings::get);

        List<T> rows = query.list(entityManager);
        boolean hasNext = rows.size() > pageSize;
        List<T> content = hasNext ? rows.subList(0, pageSize) : rows;
        return new SliceImpl<>(content, pageable, hasNext);
    }

    /**
     * Translates a Spring Data {@link Sort} into a JPQL {@code order by} clause
     * on the query's root {@link QueryBuilder}, honoring direction and null handling.
     */
    public static void applySort(Query<?> query, Sort sort, Function<String, String> sortPropertyResolver) {
        if (sort == null || sort.isUnsorted()) {
            return;
        }
        QueryBuilder<?> root = query.getRootQueryBuilder();
        if (root == null) {
            return;
        }
        OrderBy orderBy = new OrderBy();
        for (Sort.Order order : sort) {
            String customPath = sortPropertyResolver != null ? sortPropertyResolver.apply(order.getProperty()) : null;
            String direction = order.getDirection() == Sort.Direction.DESC ? "desc" : "asc";
            String nullHandling = switch (order.getNullHandling()) {
                case NULLS_FIRST -> " nulls first";
                case NULLS_LAST -> " nulls last";
                default -> "";
            };
            String property = order.getProperty();
            orderBy.addOrder(new Selector<>() {
                private static final long serialVersionUID = 1L;

                @Override
                public String createQueryFragment(AtomicInteger incrementor) {
                    String target = customPath != null ? customPath : root.getAlias(incrementor) + "." + property;
                    return target + " " + direction + nullHandling;
                }

                @Override
                public Parameter<Object> generateParameter(Object value) {
                    return null;
                }
            });
        }
        root.setOrderBy(orderBy);
    }
}
