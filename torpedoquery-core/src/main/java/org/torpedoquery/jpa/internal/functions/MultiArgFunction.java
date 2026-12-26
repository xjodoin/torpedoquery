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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Generic multi-argument JPQL function supporting custom formatting and full
 * bound parameter collection/resetting.
 *
 * @param <T> the function return type
 */
public class MultiArgFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final String format;
    private final List<Selector<?>> arguments;
    private final TorpedoProxy proxy;

    public MultiArgFunction(String format, List<Selector<?>> arguments, TorpedoProxy proxy) {
        this.format = format;
        this.arguments = new ArrayList<>(arguments);
        this.proxy = proxy;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        Object[] rendered = new Object[arguments.size()];
        for (int i = 0; i < arguments.size(); i++) {
            rendered[i] = arguments.get(i).createQueryFragment(incrementor);
        }
        return String.format(format, rendered);
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("function", value));
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        for (Selector<?> arg : arguments) {
            params.addAll(arg.getValueParameters());
        }
        return params;
    }

    @Override
    public void resetAliasesAndParams() {
        for (Selector<?> arg : arguments) {
            arg.resetAliasesAndParams();
        }
    }
}
