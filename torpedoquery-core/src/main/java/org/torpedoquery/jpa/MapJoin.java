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

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Type-safe handle returned by {@code Torpedo.joinMap(map)} for querying
 * {@code @ElementCollection} or entity {@code Map} associations (including
 * {@code Map<String, String>} where the value type is {@code final}).
 *
 * @param <K> map key type
 * @param <V> map value type
 */
public class MapJoin<K, V> implements TorpedoProxy {

    private static final long serialVersionUID = 1L;

    private final TorpedoMethodHandler methodHandler;
    private final QueryBuilder<?> joinBuilder;

    public MapJoin(TorpedoMethodHandler methodHandler, QueryBuilder<?> joinBuilder) {
        this.methodHandler = methodHandler;
        this.joinBuilder = joinBuilder;
    }

    public Function<K> key() {
        return expr("key", "key");
    }

    public Function<V> value() {
        return expr("value", "value");
    }

    public Function<java.util.Map.Entry<K, V>> entry() {
        return expr("entry", "entry");
    }

    private <R> Function<R> expr(String fn, String paramName) {
        final MapJoin<K, V> self = this;
        return new Function<>() {
            private static final long serialVersionUID = 1L;

            @Override
            public Object getProxy() {
                return self;
            }

            @Override
            public String createQueryFragment(AtomicInteger incrementor) {
                return fn + "(" + joinBuilder.getAlias(incrementor) + ")";
            }

            @Override
            public Parameter<R> generateParameter(R value) {
                return methodHandler.handle(new ParameterQueryHandler<>(paramName, value));
            }
        };
    }

    @Override
    public TorpedoMethodHandler getTorpedoMethodHandler() {
        return methodHandler;
    }
}
