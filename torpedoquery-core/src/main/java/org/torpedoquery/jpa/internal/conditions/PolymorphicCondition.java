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

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.utils.EntityNameResolver;

/**
 * Standard JPA 3.2 polymorphic type condition emitting
 * {@code type(<selector>) = <EntityName>} (or {@code <>}).
 *
 * @param <T> the base entity type
 */
public abstract class PolymorphicCondition<T> extends AbstractCondition<T> {

    private static final long serialVersionUID = 1L;

    private final Class<? extends T> condition;

    protected PolymorphicCondition(Selector selector, Class<? extends T> condition) {
        super(selector, Collections.emptyList());
        this.condition = condition;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return "type(" + getSelector().createQueryFragment(incrementor) + ") "
                + getComparator() + " " + EntityNameResolver.getEntityName(condition);
    }

    protected abstract String getComparator();
}
