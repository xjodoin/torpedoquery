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
package org.torpedoquery.jpa.internal.utils;

import jakarta.persistence.Entity;

/**
 * Resolves the JPQL entity name for a given entity class, respecting
 * {@link Entity#name()} when specified.
 */
public final class EntityNameResolver {

    private EntityNameResolver() {
    }

    /**
     * Returns the JPQL entity name for {@code entityClass}.
     *
     * @param entityClass the entity class
     * @return the configured {@link Entity#name()} or the simple class name
     */
    public static String getEntityName(Class<?> entityClass) {
        Entity entity = entityClass.getAnnotation(Entity.class);
        if (entity != null && entity.name() != null && !entity.name().trim().isEmpty()) {
            return entity.name();
        }
        return entityClass.getSimpleName();
    }
}
