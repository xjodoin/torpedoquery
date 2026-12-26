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
package org.torpedoquery.jpa.internal.functions;

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;

/**
 * Zero-argument JPQL function/keyword expression such as {@code local date},
 * {@code local time}, {@code local datetime}, {@code current_date}, etc.
 *
 * @param <T> the expression result type
 */
public class LiteralFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final String expression;
    private final TorpedoProxy proxy;

    public LiteralFunction(String expression, TorpedoProxy proxy) {
        this.expression = expression;
        this.proxy = proxy;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return expression;
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("function", value));
    }
}
