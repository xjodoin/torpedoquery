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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.hibernate.SharedSessionContract;
import org.hibernate.query.SelectionQuery;
import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Hibernate 6/7 HQL Common Table Expression (CTE) query:
 * {@code with <cteName> as ( <cteQuery> ) <mainQuery>}.
 *
 * <p>In Hibernate 7 HQL, CTE column names are defined as {@code select expr as colName}
 * aliases inside the CTE body rather than {@code with name(col1, col2) as (...)}.</p>
 *
 * @param <T> the main query result type
 */
public class CteQuery<T> {

    public static final class CteDefinition {
        private final String name;
        private final Query<?> body;
        private final String[] columns;
        private final String recursiveBranchHql;

        CteDefinition(String name, String[] columns, Query<?> body, String recursiveBranchHql) {
            this.name = name;
            this.columns = columns;
            this.body = body;
            this.recursiveBranchHql = recursiveBranchHql;
        }
    }

    private final List<CteDefinition> ctes = new ArrayList<>();
    private final String mainQueryTemplate;
    private final Query<?> mainQuery;
    private final Class<T> resultType;

    CteQuery(List<CteDefinition> ctes, String mainQueryTemplate, Query<?> mainQuery, Class<T> resultType) {
        this.ctes.addAll(ctes);
        this.mainQueryTemplate = mainQueryTemplate;
        this.mainQuery = mainQuery;
        this.resultType = resultType;
    }

    public String getQuery() {
        reset();
        return getQuery(new AtomicInteger());
    }

    public String getQuery(AtomicInteger incrementor) {
        StringBuilder sb = new StringBuilder("with ");
        for (int i = 0; i < ctes.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            CteDefinition def = ctes.get(i);
            String baseHql = applyColumnAliases(def.body.getQuery(incrementor), def.columns);
            sb.append(def.name).append(" as (").append(baseHql);
            if (def.recursiveBranchHql != null && !def.recursiveBranchHql.isBlank()) {
                sb.append(" union all ").append(def.recursiveBranchHql);
            }
            sb.append(')');
        }
        sb.append(' ');
        if (mainQuery != null) {
            sb.append(mainQuery.getQuery(incrementor));
        } else {
            sb.append(mainQueryTemplate);
        }
        return sb.toString().trim();
    }

    /**
     * Converts optional column names into HQL {@code expr as colName} select
     * aliases so Hibernate 7 accepts the CTE definition cleanly.
     */
    static String applyColumnAliases(String bodyHql, String[] columns) {
        if (columns == null || columns.length == 0) {
            return bodyHql;
        }
        String lower = bodyHql.toLowerCase();
        int selectIdx = lower.indexOf("select ");
        int fromIdx = lower.indexOf(" from ");
        if (selectIdx != 0 || fromIdx < 0) {
            return bodyHql;
        }
        String selectClause = bodyHql.substring(7, fromIdx);
        List<String> parts = splitTopLevelComma(selectClause);
        if (parts.size() != columns.length) {
            return bodyHql;
        }
        StringBuilder aliased = new StringBuilder("select ");
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                aliased.append(", ");
            }
            aliased.append(parts.get(i).trim()).append(" as ").append(columns[i]);
        }
        aliased.append(bodyHql.substring(fromIdx));
        return aliased.toString();
    }

    private static List<String> splitTopLevelComma(String s) {
        List<String> result = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (c == ',' && depth == 0) {
                result.add(s.substring(start, i));
                start = i + 1;
            }
        }
        result.add(s.substring(start));
        return result;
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

    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        for (CteDefinition def : ctes) {
            params.addAll(def.body.getValueParameters());
        }
        if (mainQuery != null) {
            params.addAll(mainQuery.getValueParameters());
        }
        return params;
    }

    private void reset() {
        for (CteDefinition def : ctes) {
            def.body.resetAliasesAndParams();
        }
        if (mainQuery != null) {
            mainQuery.resetAliasesAndParams();
        }
    }

    @SuppressWarnings("unchecked")
    public SelectionQuery<T> toSelectionQuery(SharedSessionContract session) {
        try {
            String hql = getQuery();
            SelectionQuery<T> sq = resultType != null
                    ? session.createSelectionQuery(hql, resultType)
                    : (SelectionQuery<T>) session.createSelectionQuery(hql);
            for (ValueParameter<?> param : getValueParameters()) {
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

    public List<T> list(SharedSessionContract session) {
        return toSelectionQuery(session).getResultList();
    }

    public Optional<T> get(SharedSessionContract session) {
        return Optional.ofNullable(toSelectionQuery(session).getSingleResultOrNull());
    }

    public Stream<T> stream(SharedSessionContract session) {
        return toSelectionQuery(session).getResultStream();
    }
}
