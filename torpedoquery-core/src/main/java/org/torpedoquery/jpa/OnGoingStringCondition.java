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

public interface OnGoingStringCondition<T> extends OnGoingComparableCondition<T> {

    OnGoingLogicalCondition like(String likeValue);

    OnGoingLikeCondition like();

    OnGoingLikeCondition notLike();

    OnGoingLogicalCondition notLike(String notLikeValue);

    /**
     * Portable case-insensitive {@code LIKE} ({@code lower(field) like lower(:param)}).
     *
     * @return fluent like condition builder
     */
    OnGoingLikeCondition ilike();

    /**
     * Portable case-insensitive {@code LIKE} with explicit pattern.
     *
     * @param likeValue pattern containing wildcards
     * @return logical condition
     */
    OnGoingLogicalCondition ilike(String likeValue);

    /**
     * Portable case-insensitive equality ({@code lower(field) = lower(:param)}).
     *
     * @param value string to compare
     * @return logical condition
     */
    OnGoingLogicalCondition eqIgnoreCase(String value);
}
