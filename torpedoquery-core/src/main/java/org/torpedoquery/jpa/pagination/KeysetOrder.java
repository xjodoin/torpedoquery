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

import java.util.Objects;

import org.torpedoquery.jpa.SerializableFunction;

/**
 * Sort key specification for {@link KeysetPagination}. Always include a unique
 * tie-breaker (typically {@code id}) as the final order key for deterministic paging.
 */
public final class KeysetOrder {

    private final String propertyPath;
    private final boolean ascending;

    public KeysetOrder(String propertyPath, boolean ascending) {
        if (propertyPath == null || propertyPath.isBlank()) {
            throw new IllegalArgumentException("propertyPath must not be blank");
        }
        this.propertyPath = propertyPath;
        this.ascending = ascending;
    }

    public static KeysetOrder asc(String propertyPath) {
        return new KeysetOrder(propertyPath, true);
    }

    public static KeysetOrder desc(String propertyPath) {
        return new KeysetOrder(propertyPath, false);
    }

    public static <T> KeysetOrder asc(SerializableFunction<T, ?> getter) {
        Objects.requireNonNull(getter, "getter must not be null");
        return asc(getter.resolvePropertyName());
    }

    public static <T> KeysetOrder desc(SerializableFunction<T, ?> getter) {
        Objects.requireNonNull(getter, "getter must not be null");
        return desc(getter.resolvePropertyName());
    }

    public String getPropertyPath() {
        return propertyPath;
    }

    public boolean isAscending() {
        return ascending;
    }

    public KeysetOrder reversed() {
        return new KeysetOrder(propertyPath, !ascending);
    }

    @Override
    public String toString() {
        return propertyPath + (ascending ? " asc" : " desc");
    }
}
