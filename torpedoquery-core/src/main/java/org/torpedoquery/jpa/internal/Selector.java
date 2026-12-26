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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Represents a selectable JPQL expression (entity alias, attribute path,
 * function, subquery, or literal).
 *
 * @param <T> the expression result type
 */
public interface Selector<T> extends Serializable {

    /**
     * Renders this selector's JPQL fragment.
     *
     * @param incrementor alias/parameter counter
     * @return the JPQL fragment
     */
    String createQueryFragment(AtomicInteger incrementor);

    /**
     * Creates a parameter referencing {@code value} in relation to this selector.
     *
     * @param value the comparison value
     * @return the parameter representation
     */
    Parameter<T> generateParameter(T value);

    /**
     * Returns any bound {@link ValueParameter}s owned directly by this selector
     * (for example, inside {@code CASE WHEN}, {@code REPLACE}, or {@code FILTER}).
     *
     * @return list of bound value parameters (empty by default)
     */
    default List<ValueParameter<?>> getValueParameters() {
        return Collections.emptyList();
    }

    /**
     * Resets any cached parameter names or aliases owned by this selector so a
     * query can be cleanly re-rendered.
     */
    default void resetAliasesAndParams() {
        for (ValueParameter<?> param : getValueParameters()) {
            param.resetName();
        }
    }
}
