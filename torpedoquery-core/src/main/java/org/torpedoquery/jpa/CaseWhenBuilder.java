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

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.MethodCall;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.AbstractCallHandler;
import org.torpedoquery.jpa.internal.handlers.QueryHandler;
import org.torpedoquery.jpa.internal.handlers.ValueHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.selectors.LiteralValueSelector;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Fluent builder for JPQL {@code case when ... then ... else ... end} expressions.
 *
 * @param <T> the result expression type
 */
public class CaseWhenBuilder<T> {

    private final List<CaseWhenFunction.Branch> branches = new ArrayList<>();
    private Condition pendingCondition;
    private TorpedoProxy proxy;

    public CaseWhenBuilder() {
        this.proxy = TorpedoMagic.getQuery();
    }

    public CaseWhenBuilder<T> when(OnGoingLogicalCondition condition) {
        this.pendingCondition = (Condition) condition;
        return this;
    }

    public CaseWhenBuilder<T> then(T value) {
        Selector<?> resultSelector = resolveSelector(value);
        branches.add(new CaseWhenFunction.Branch(pendingCondition, resultSelector));
        pendingCondition = null;
        return this;
    }

    public CaseWhenBuilder<T> then(Function<T> function) {
        Selector<?> resultSelector = resolveSelector(function);
        branches.add(new CaseWhenFunction.Branch(pendingCondition, resultSelector));
        pendingCondition = null;
        return this;
    }

    public ComparableFunction<T> otherwise(T value) {
        Selector<?> elseSelector = resolveSelector(value);
        return new CaseWhenFunction<>(proxy, branches, elseSelector);
    }

    public ComparableFunction<T> otherwise(Function<T> function) {
        Selector<?> elseSelector = resolveSelector(function);
        return new CaseWhenFunction<>(proxy, branches, elseSelector);
    }

    public ComparableFunction<T> end() {
        return new CaseWhenFunction<>(proxy, branches, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Selector<?> resolveSelector(Object value) {
        if (value instanceof Function<?> fn) {
            if (proxy == null && fn.getProxy() instanceof TorpedoProxy tp) {
                proxy = tp;
            }
            return fn;
        }
        TorpedoMethodHandler handler = TorpedoMagic.getTorpedoMethodHandler(value);
        if (handler != null) {
            if (value instanceof TorpedoProxy || isPendingMethodCallResult(value, handler.getMethods().peekFirst())) {
                Selector<?> captured = handler.handle(new SelectorCaptureHandler(value));
                if (captured != null) {
                    if (proxy == null) {
                        proxy = TorpedoMagic.getQuery();
                    }
                    return captured;
                }
            }
        }
        if (value == null) {
            return new RawJpqlSelector<>("null");
        }
        return new LiteralValueSelector<>(new ValueParameter<>("case", value));
    }

    private static boolean isPendingMethodCallResult(Object value, MethodCall call) {
        if (call == null) {
            return false;
        }
        if (value == null) {
            return true;
        }
        if (value instanceof org.torpedoquery.jpa.internal.utils.ProxyFactoryFactory.TorpedoHandlerAware
                && !(value instanceof TorpedoProxy)) {
            return true;
        }
        Class<?> rt = call.getMethod().getReturnType();
        return rt.isPrimitive() && value.equals(org.torpedoquery.jpa.internal.utils.Defaults.defaultValue(rt));
    }

    private static final class SelectorCaptureHandler extends AbstractCallHandler<Selector<?>>
            implements QueryHandler<Selector<?>>, ValueHandler<Selector<?>> {
        private final Object param;

        SelectorCaptureHandler(Object param) {
            this.param = param;
        }

        @Override
        public Selector<?> handleCall(Map<Object, QueryBuilder<?>> proxyQueryBuilders, Deque<MethodCall> methods) {
            return handleValue(this, proxyQueryBuilders, methods.iterator(), param);
        }

        @Override
        public Selector<?> handle(TorpedoProxy proxy, QueryBuilder queryBuilder, Selector selector) {
            return selector;
        }
    }

    private static final class RawJpqlSelector<V> implements Selector<V> {
        private static final long serialVersionUID = 1L;
        private final String literal;

        RawJpqlSelector(String literal) {
            this.literal = literal;
        }

        @Override
        public String createQueryFragment(java.util.concurrent.atomic.AtomicInteger incrementor) {
            return literal;
        }

        @Override
        public org.torpedoquery.jpa.internal.Parameter<V> generateParameter(V value) {
            return null;
        }
    }
}
