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
package org.torpedoquery.jpa.internal.handlers;

import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.OrderByFunction;
import org.torpedoquery.jpa.internal.MethodCall;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Handler for {@code asc(...)} and {@code desc(...)} supporting both entity
 * properties and arbitrary JPQL functions as well as {@code nulls first}/{@code nulls last}.
 *
 * @param <T> the ordered expression type
 */
public abstract class OrderByFunctionHandler<T> extends AbstractCallHandler<OrderByFunction<T>>
        implements QueryHandler<OrderByFunction<T>>, OrderByFunction<T>, ValueHandler<OrderByFunction<T>> {

    private static final long serialVersionUID = 1L;

    private final Object value;
    private Selector<?> selector;
    private Object proxy;
    private String nullPrecedence;

    protected OrderByFunctionHandler() {
        this(null);
    }

    protected OrderByFunctionHandler(Object value) {
        this.value = value;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        String base = selector.createQueryFragment(incrementor) + " " + getFunctionName();
        return nullPrecedence != null ? base + " " + nullPrecedence : base;
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    @Override
    public OrderByFunction<T> handleCall(Map<Object, QueryBuilder<?>> proxyQueryBuilders, Deque<MethodCall> methods) {
        return handleValue(this, proxyQueryBuilders, methods.iterator(), value);
    }

    @Override
    public OrderByFunction<T> handle(TorpedoProxy proxy, QueryBuilder queryBuilder, Selector selector) {
        this.proxy = proxy;
        this.selector = selector;
        return this;
    }

    @Override
    public OrderByFunction<T> nullsFirst() {
        this.nullPrecedence = "nulls first";
        return this;
    }

    @Override
    public OrderByFunction<T> nullsLast() {
        this.nullPrecedence = "nulls last";
        return this;
    }

    protected abstract String getFunctionName();

    @Override
    public Parameter<T> generateParameter(T value) {
        return null;
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        return selector != null ? selector.getValueParameters() : List.of();
    }

    @Override
    public void resetAliasesAndParams() {
        if (selector != null) {
            selector.resetAliasesAndParams();
        }
    }
}
