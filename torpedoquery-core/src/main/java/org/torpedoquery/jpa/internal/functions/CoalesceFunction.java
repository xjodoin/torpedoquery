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
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;

public class CoalesceFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final List<Selector<?>> selectors = new ArrayList<>();
    private TorpedoProxy proxy;

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        StringBuilder stringBuilder = new StringBuilder();
        Iterator<Selector<?>> iterator = selectors.iterator();
        stringBuilder.append("coalesce(").append(iterator.next().createQueryFragment(incrementor));

        while (iterator.hasNext()) {
            stringBuilder.append(',').append(iterator.next().createQueryFragment(incrementor));
        }

        stringBuilder.append(')');
        return stringBuilder.toString();
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    public void addSelector(Selector<?> selector) {
        selectors.add(selector);
    }

    public void setQuery(TorpedoProxy proxy) {
        if (proxy != null) {
            this.proxy = proxy;
        }
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("function", value));
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        for (Selector<?> selector : selectors) {
            params.addAll(selector.getValueParameters());
        }
        return params;
    }

    @Override
    public void resetAliasesAndParams() {
        for (Selector<?> selector : selectors) {
            selector.resetAliasesAndParams();
        }
    }
}
