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
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.query.SelectorParameter;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * JPQL constructor expression ({@code new pkg.Dto(arg1, arg2, ...)}).
 * Supports zero-argument constructors and record types.
 *
 * @param <T> the projected DTO or record type
 */
public class DynamicInstantiationFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final List<Selector<?>> selectors = new ArrayList<>();
    private final Class<T> targetType;
    private TorpedoProxy proxy;

    public DynamicInstantiationFunction(T object) {
        this((Class<T>) object.getClass());
    }

    public DynamicInstantiationFunction(Class<T> targetType) {
        this.targetType = targetType;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("new ").append(targetType.getName()).append('(');

        for (int i = 0; i < selectors.size(); i++) {
            if (i > 0) {
                stringBuilder.append(", ");
            }
            stringBuilder.append(selectors.get(i).createQueryFragment(incrementor));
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
        this.proxy = proxy;
    }

    public Class<T> getTargetType() {
        return targetType;
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return new SelectorParameter<>(this);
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
