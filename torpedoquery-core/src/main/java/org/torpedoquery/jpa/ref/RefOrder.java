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

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Ordering specification for {@link RefQuery}, supporting {@code nulls first}
 * and {@code nulls last} without ByteBuddy proxies.
 */
public final class RefOrder implements Selector<Object> {

    private static final long serialVersionUID = 1L;

    public enum NullsOrder {
        DEFAULT(""),
        NULLS_FIRST(" nulls first"),
        NULLS_LAST(" nulls last");

        private final String jpql;

        NullsOrder(String jpql) {
            this.jpql = jpql;
        }

        String jpql() {
            return jpql;
        }
    }

    private final RefPath<?> path;
    private final boolean ascending;
    private final NullsOrder nullsOrder;

    public RefOrder(RefPath<?> path, boolean ascending, NullsOrder nullsOrder) {
        this.path = path;
        this.ascending = ascending;
        this.nullsOrder = nullsOrder != null ? nullsOrder : NullsOrder.DEFAULT;
    }

    public RefOrder nullsFirst() {
        return new RefOrder(path, ascending, NullsOrder.NULLS_FIRST);
    }

    public RefOrder nullsLast() {
        return new RefOrder(path, ascending, NullsOrder.NULLS_LAST);
    }

    public RefPath<?> getPath() {
        return path;
    }

    public boolean isAscending() {
        return ascending;
    }

    public NullsOrder getNullsOrder() {
        return nullsOrder;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return path.createQueryFragment(incrementor)
                + (ascending ? " asc" : " desc")
                + nullsOrder.jpql();
    }

    /**
     * Renders only the ordering expression without {@code asc}/{@code desc} or
     * {@code nulls} clauses (used for two-phase {@code group by} generation).
     *
     * @param incrementor alias/parameter counter
     * @return bare JPQL expression
     */
    public String createExpressionFragment(AtomicInteger incrementor) {
        return path.createQueryFragment(incrementor);
    }

    @Override
    public Parameter<Object> generateParameter(Object value) {
        return new ValueParameter<>("order", value);
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        return path.getValueParameters();
    }

    @Override
    public void resetAliasesAndParams() {
        path.resetAliasesAndParams();
    }
}
