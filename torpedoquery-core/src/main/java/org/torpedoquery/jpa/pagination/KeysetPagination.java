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
package org.torpedoquery.jpa.pagination;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.core.TorpedoQueryException;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.query.DefaultQuery;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Executes deterministic keyset / cursor (seek) pagination over any single-root
 * TorpedoQuery without using {@code OFFSET}.
 *
 * <p>Generates a lexicographic seek predicate across all supplied {@link KeysetOrder}
 * keys, e.g. for {@code (pages asc, id asc)}:</p>
 * <pre>{@code
 * (book_0.pages > :__ks_0 or (book_0.pages = :__ks_0 and book_0.id > :__ks_1))
 * order by book_0.pages asc, book_0.id asc
 * }</pre>
 */
public final class KeysetPagination {

    private KeysetPagination() {
    }

    /**
     * Fetches a forward page using keyset pagination.
     *
     * @param baseQuery single-root query defining {@code FROM}, joins, and {@code WHERE}
     * @param em        JPA entity manager
     * @param pageSize  maximum items to return
     * @param cursor    cursor from previous page, or {@code null} for the first page
     * @param orders    sort keys (include a unique tie-breaker like {@code id} last)
     * @param <T>       entity type
     * @return {@link KeysetPage} containing content, {@code hasNext}, and cursors
     */
    public static <T> KeysetPage<T> fetch(Query<T> baseQuery,
                                          EntityManager em,
                                          int pageSize,
                                          KeysetCursor cursor,
                                          KeysetOrder... orders) {
        return fetch(baseQuery, em, pageSize, cursor, false, List.of(orders));
    }

    /**
     * Fetches a forward or backward page using keyset pagination.
     *
     * @param baseQuery single-root query defining {@code FROM}, joins, and {@code WHERE}
     * @param em        JPA entity manager
     * @param pageSize  maximum items to return
     * @param cursor    boundary cursor, or {@code null} for the initial page
     * @param backward  {@code true} to scroll backward before {@code cursor}
     * @param orders    sort keys (in forward order)
     * @param <T>       entity type
     * @return {@link KeysetPage}
     */
    @SuppressWarnings("unchecked")
    public static <T> KeysetPage<T> fetch(Query<T> baseQuery,
                                          EntityManager em,
                                          int pageSize,
                                          KeysetCursor cursor,
                                          boolean backward,
                                          List<KeysetOrder> orders) {
        if (pageSize <= 0) {
            throw new IllegalArgumentException("pageSize must be positive");
        }
        if (orders == null || orders.isEmpty()) {
            throw new IllegalArgumentException("Keyset pagination requires at least one KeysetOrder key");
        }
        QueryBuilder<?> qb = baseQuery.getRootQueryBuilder();
        if (qb == null) {
            throw new TorpedoQueryException("Keyset pagination requires a single-root query.");
        }

        List<KeysetOrder> effectiveOrders = new ArrayList<>(orders.size());
        for (KeysetOrder o : orders) {
            effectiveOrders.add(backward ? o.reversed() : o);
        }

        try {
            baseQuery.resetAliasesAndParams();
            AtomicInteger incrementor = new AtomicInteger();
            String rootAlias = qb.getAlias(incrementor);

            StringBuilder ql = new StringBuilder();
            if (baseQuery instanceof DefaultQuery<?> dq) {
                dq.appendSelect(ql, incrementor);
            } else {
                ql.append("select ").append(rootAlias);
            }
            ql.append(" from ").append(qb.getEntityName()).append(' ').append(rootAlias);
            ql.append(qb.getJoins(incrementor));

            StringBuilder where = qb.appendWhereClause(new StringBuilder(), incrementor);
            Map<String, Object> keysetParams = new LinkedHashMap<>();

            if (cursor != null && !cursor.isEmpty()) {
                String seekPredicate = buildSeekPredicate(rootAlias, effectiveOrders, cursor.getValues(), keysetParams);
                if (where.length() == 0) {
                    where.append(" where ").append(seekPredicate).append(' ');
                } else {
                    where.append("and ").append(seekPredicate).append(' ');
                }
            }
            ql.append(where);
            ql.append(qb.appendGroupBy(new StringBuilder(), incrementor));
            ql.append(" order by ");
            for (int i = 0; i < effectiveOrders.size(); i++) {
                if (i > 0) {
                    ql.append(", ");
                }
                KeysetOrder o = effectiveOrders.get(i);
                ql.append(rootAlias).append('.').append(o.getPropertyPath())
                        .append(o.isAscending() ? " asc" : " desc");
            }

            String hql = ql.toString().trim();
            Class<T> resultType = baseQuery.getResultType();
            TypedQuery<T> tq = resultType != null
                    ? em.createQuery(hql, resultType)
                    : (TypedQuery<T>) em.createQuery(hql);
            tq.setMaxResults(pageSize + 1);
            if (baseQuery.getLockMode() != null) {
                tq.setLockMode(baseQuery.getLockMode());
            }
            if (baseQuery.getFlushMode() != null) {
                tq.setFlushMode(baseQuery.getFlushMode());
            }
            baseQuery.getHints().forEach(tq::setHint);
            for (ValueParameter<?> param : baseQuery.getValueParameters()) {
                if (param.getName() != null) {
                    tq.setParameter(param.getName(), param.getValue());
                }
            }
            keysetParams.forEach(tq::setParameter);

            List<T> fetched = tq.getResultList();
            boolean hasMore = fetched.size() > pageSize;
            List<T> content = hasMore ? new ArrayList<>(fetched.subList(0, pageSize)) : new ArrayList<>(fetched);
            if (backward) {
                Collections.reverse(content);
            }

            KeysetCursor nextCursor = (!content.isEmpty() && (backward ? (cursor != null && !cursor.isEmpty()) : hasMore))
                    ? extractCursor(content.get(content.size() - 1), orders)
                    : null;
            KeysetCursor prevCursor = (!content.isEmpty() && (backward ? hasMore : (cursor != null && !cursor.isEmpty())))
                    ? extractCursor(content.get(0), orders)
                    : null;

            return new KeysetPage<>(content, pageSize, hasMore, nextCursor, prevCursor);
        } finally {
            if (!TorpedoMagic.isInSession()) {
                TorpedoMagic.clear();
            }
        }
    }

    private static String buildSeekPredicate(String rootAlias,
                                               List<KeysetOrder> orders,
                                               Map<String, Object> cursorValues,
                                               Map<String, Object> params) {
        List<String> keys = new ArrayList<>(orders.size());
        for (int i = 0; i < orders.size(); i++) {
            String prop = orders.get(i).getPropertyPath();
            if (!cursorValues.containsKey(prop)) {
                throw new IllegalArgumentException(
                        "Keyset cursor is missing value for sort key '" + prop + "'. Present keys: " + cursorValues.keySet());
            }
            String pName = "__ks_" + i;
            params.put(pName, cursorValues.get(prop));
            keys.add(pName);
        }

        if (orders.size() == 1) {
            KeysetOrder o = orders.get(0);
            String op = o.isAscending() ? ">" : "<";
            return rootAlias + "." + o.getPropertyPath() + " " + op + " :" + keys.get(0);
        }

        StringBuilder orClause = new StringBuilder("(");
        for (int i = 0; i < orders.size(); i++) {
            if (i > 0) {
                orClause.append(" or ");
            }
            orClause.append('(');
            for (int j = 0; j < i; j++) {
                if (j > 0) {
                    orClause.append(" and ");
                }
                orClause.append(rootAlias).append('.').append(orders.get(j).getPropertyPath())
                        .append(" = :").append(keys.get(j));
            }
            if (i > 0) {
                orClause.append(" and ");
            }
            KeysetOrder current = orders.get(i);
            String op = current.isAscending() ? ">" : "<";
            orClause.append(rootAlias).append('.').append(current.getPropertyPath())
                    .append(' ').append(op).append(" :").append(keys.get(i));
            orClause.append(')');
        }
        orClause.append(')');
        return orClause.toString();
    }

    /**
     * Extracts a {@link KeysetCursor} from an entity instance for the given sort keys.
     *
     * @param entity row instance
     * @param orders sort keys
     * @return extracted cursor map
     */
    public static KeysetCursor extractCursor(Object entity, List<KeysetOrder> orders) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (KeysetOrder order : orders) {
            values.put(order.getPropertyPath(), readPropertyPath(entity, order.getPropertyPath()));
        }
        return new KeysetCursor(values);
    }

    /**
     * Reads a dot-separated property path (getter, record accessor, or field) from an object.
     *
     * @param target       root object
     * @param propertyPath e.g. {@code "pages"} or {@code "address.city"}
     * @return extracted value
     */
    public static Object readPropertyPath(Object target, String propertyPath) {
        Object current = target;
        for (String segment : propertyPath.split("\\.")) {
            if (current == null) {
                return null;
            }
            current = readSingleProperty(current, segment);
        }
        return current;
    }

    private static Object readSingleProperty(Object target, String name) {
        Class<?> cls = target.getClass();
        String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String candidate : new String[]{"get" + cap, "is" + cap, name}) {
            try {
                Method m = cls.getMethod(candidate);
                if (!m.canAccess(target)) {
                    m.setAccessible(true);
                }
                return m.invoke(target);
            } catch (NoSuchMethodException ignored) {
                // try next candidate
            } catch (ReflectiveOperationException e) {
                throw new TorpedoQueryException("Failed to read cursor property '" + name + "' on " + cls.getName(), e);
            }
        }
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            } catch (ReflectiveOperationException e) {
                throw new TorpedoQueryException("Failed to read cursor field '" + name + "' on " + cls.getName(), e);
            }
        }
        throw new TorpedoQueryException("Unable to resolve cursor property '" + name + "' on " + cls.getName());
    }
}
