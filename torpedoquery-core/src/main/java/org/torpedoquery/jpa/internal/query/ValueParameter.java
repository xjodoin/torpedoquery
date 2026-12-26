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
package org.torpedoquery.jpa.internal.query;

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Parameter;

/**
 * Named JPQL parameter holding a bound runtime value.
 *
 * @param <T> the parameter value type
 */
public class ValueParameter<T> implements Parameter<T> {

    private static final long serialVersionUID = 1L;

    private final String fieldName;
    private final T value;
    private String name;

    /**
     * Creates a new value parameter.
     *
     * @param fieldName base parameter name (typically the attribute name)
     * @param value     the bound runtime value
     */
    public ValueParameter(String fieldName, T value) {
        this.fieldName = fieldName;
        this.value = value;
    }

    @Override
    public String generate(AtomicInteger incrementor) {
        if (name == null) {
            name = fieldName + "_" + incrementor.getAndIncrement();
        }
        return ":" + name;
    }

    /**
     * Clears the generated parameter name so the parameter can be re-numbered
     * cleanly during a new render pass (for example, when embedding a subquery).
     */
    public void resetName() {
        this.name = null;
    }

    /**
     * Returns the generated parameter name without leading colon.
     *
     * @return the parameter name, or {@code null} if not yet rendered
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the bound parameter value.
     *
     * @return the parameter value
     */
    public T getValue() {
        return value;
    }
}
