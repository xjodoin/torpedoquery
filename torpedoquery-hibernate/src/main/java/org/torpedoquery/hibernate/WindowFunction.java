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
package org.torpedoquery.hibernate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ArrayCallHandler;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.handlers.ValueHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Hibernate 6/7 HQL window function expression:
 * {@code <expr> over ([partition by ...] [order by ...])}.
 *
 * @param <T> the window function return type
 */
public class WindowFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final String functionName;
    private final Selector<?> innerSelector;
    private final TorpedoProxy proxy;
    private final TorpedoMethodHandler methodHandler;
    private final List<Selector<?>> partitionBy = new ArrayList<>();
    private final List<Selector<?>> orderBy = new ArrayList<>();

    WindowFunction(String functionName, Selector<?> innerSelector, TorpedoProxy proxy, TorpedoMethodHandler methodHandler) {
        this.functionName = functionName;
        this.innerSelector = innerSelector;
        this.proxy = proxy;
        this.methodHandler = methodHandler;
    }

    /**
     * Adds {@code partition by} expressions to the window specification.
     *
     * @param expressions entity fields or functions
     * @return this window function
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public WindowFunction<T> partitionBy(Object... expressions) {
        captureSelectors(expressions, partitionBy);
        return this;
    }

    /**
     * Adds {@code order by} expressions to the window specification.
     *
     * @param expressions entity fields or {@code asc(...)}/{@code desc(...)} functions
     * @return this window function
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public WindowFunction<T> orderBy(Object... expressions) {
        captureSelectors(expressions, orderBy);
        return this;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void captureSelectors(Object[] expressions, List<Selector<?>> target) {
        TorpedoMethodHandler handler = methodHandler != null ? methodHandler : TorpedoMagic.getTorpedoMethodHandler();
        if (handler == null) {
            for (Object expr : expressions) {
                if (expr instanceof Selector<?> s) {
                    target.add(s);
                }
            }
            return;
        }
        handler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (p, qb, selector) -> {
                    target.add(selector);
                    return null;
                },
                expressions));
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        StringBuilder sb = new StringBuilder();
        if (innerSelector != null) {
            sb.append(innerSelector.createQueryFragment(incrementor));
        } else {
            sb.append(functionName);
        }
        sb.append(" over (");
        boolean hasPartition = !partitionBy.isEmpty();
        if (hasPartition) {
            sb.append("partition by ");
            appendSelectors(sb, partitionBy, incrementor);
        }
        if (!orderBy.isEmpty()) {
            if (hasPartition) {
                sb.append(' ');
            }
            sb.append("order by ");
            appendSelectors(sb, orderBy, incrementor);
        }
        sb.append(')');
        return sb.toString();
    }

    private static void appendSelectors(StringBuilder sb, List<Selector<?>> selectors, AtomicInteger incrementor) {
        for (int i = 0; i < selectors.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(selectors.get(i).createQueryFragment(incrementor));
        }
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("window", value));
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        if (innerSelector != null) {
            params.addAll(innerSelector.getValueParameters());
        }
        for (Selector<?> s : partitionBy) {
            params.addAll(s.getValueParameters());
        }
        for (Selector<?> s : orderBy) {
            params.addAll(s.getValueParameters());
        }
        return params;
    }

    @Override
    public void resetAliasesAndParams() {
        if (innerSelector != null) {
            innerSelector.resetAliasesAndParams();
        }
        for (Selector<?> s : partitionBy) {
            s.resetAliasesAndParams();
        }
        for (Selector<?> s : orderBy) {
            s.resetAliasesAndParams();
        }
    }
}
