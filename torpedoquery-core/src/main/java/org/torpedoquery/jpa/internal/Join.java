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
package org.torpedoquery.jpa.internal;

import java.io.Serializable;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Internal representation of a JPQL join clause.
 */
public interface Join extends Serializable {

    /**
     * Appends where-clause conditions associated with the joined entity.
     *
     * @param builder     the target buffer
     * @param incrementor alias/parameter counter
     */
    void appendWhereClause(StringBuilder builder, AtomicInteger incrementor);

    /**
     * Renders the join clause (including {@code fetch} when configured).
     *
     * @param alias       the parent entity alias
     * @param incrementor alias/parameter counter
     * @return the JPQL join fragment
     */
    String getJoin(String alias, AtomicInteger incrementor);

    /**
     * Renders the join clause without {@code fetch} so it is valid inside a
     * derived {@code count} query.
     *
     * @param alias       the parent entity alias
     * @param incrementor alias/parameter counter
     * @return the JPQL join fragment without {@code fetch}
     */
    default String getJoinForCount(String alias, AtomicInteger incrementor) {
        return getJoin(alias, incrementor);
    }

    /**
     * Returns all bound parameters attached to this join or its subtree.
     *
     * @return list of value parameters
     */
    List<ValueParameter<?>> getParams();

    /**
     * Appends group-by fragments associated with the joined entity.
     *
     * @param builder     the target buffer
     * @param incrementor alias/parameter counter
     */
    void appendGroupBy(StringBuilder builder, AtomicInteger incrementor);

    /**
     * Resets cached aliases and parameter names for this join and its children.
     */
    default void resetAliasesAndParams() {
    }
}
