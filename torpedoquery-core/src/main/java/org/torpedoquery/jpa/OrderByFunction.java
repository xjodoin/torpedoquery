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

/**
 * Function returned by {@code asc(...)} and {@code desc(...)} supporting
 * standard JPA 3.2 {@code nulls first} / {@code nulls last} ordering modifiers.
 *
 * @param <T> the ordered expression type
 */
public interface OrderByFunction<T> extends Function<T> {

    /**
     * Appends {@code nulls first} to this order-by expression.
     *
     * @return this order-by function
     */
    OrderByFunction<T> nullsFirst();

    /**
     * Appends {@code nulls last} to this order-by expression.
     *
     * @return this order-by function
     */
    OrderByFunction<T> nullsLast();
}
