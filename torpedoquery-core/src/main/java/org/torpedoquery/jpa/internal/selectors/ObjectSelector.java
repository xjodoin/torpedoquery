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
package org.torpedoquery.jpa.internal.selectors;

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.query.SelectorParameter;
import org.torpedoquery.jpa.internal.utils.FieldUtils;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Selector referencing an entity alias directly.
 *
 * @param <T> the entity type
 */
public class ObjectSelector<T> implements Selector<T> {

    private static final long serialVersionUID = 1L;

    private final QueryBuilder<?> builder;

    public ObjectSelector(QueryBuilder<?> builder) {
        this.builder = builder;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return builder.getAlias(incrementor);
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        if (value instanceof TorpedoProxy proxy) {
            QueryBuilder<?> otherBuilder = proxy.getTorpedoMethodHandler().getQueryBuilder(proxy);
            if (otherBuilder != null) {
                return new SelectorParameter<>(new ObjectSelector<>(otherBuilder));
            }
        }
        TorpedoMethodHandler handler = TorpedoMagic.getTorpedoMethodHandler();
        String paramName = FieldUtils.decapitalize(builder.getEntityName());
        if (handler != null) {
            return handler.handle(new ParameterQueryHandler<>(paramName, value));
        }
        return new org.torpedoquery.jpa.internal.query.ValueParameter<>(paramName, value);
    }
}
