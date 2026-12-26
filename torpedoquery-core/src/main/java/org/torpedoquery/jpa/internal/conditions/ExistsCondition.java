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
package org.torpedoquery.jpa.internal.conditions;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.Query;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;

/**
 * JPQL {@code exists ( <subquery> )} / {@code not exists ( <subquery> )} condition.
 */
public class ExistsCondition implements Condition {

    private static final long serialVersionUID = 1L;

    private final Query<?> subQuery;
    private final boolean negated;

    public ExistsCondition(Query<?> subQuery, boolean negated) {
        this.subQuery = subQuery;
        this.negated = negated;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        String prefix = negated ? "not exists" : "exists";
        return prefix + " ( " + subQuery.getQuery(incrementor) + " )";
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public List<Parameter> getParameters() {
        return (List) subQuery.getValueParameters();
    }

    @Override
    public void resetAliasesAndParams() {
        subQuery.resetAliasesAndParams();
    }
}
