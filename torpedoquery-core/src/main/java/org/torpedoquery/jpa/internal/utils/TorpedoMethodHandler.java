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
package org.torpedoquery.jpa.internal.utils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.MethodCall;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.QueryHandler;

/**
 * Records method calls made against TorpedoQuery entity proxies so they can be
 * translated into type-safe JPQL/HQL fragments.
 */
public class TorpedoMethodHandler implements TorpedoInvocationHandler, TorpedoProxy {

    private static final long serialVersionUID = 1L;

    private final Map<Object, QueryBuilder<?>> proxyQueryBuilders = new IdentityHashMap<>(4);
    private final Deque<MethodCall> methods = new java.util.ArrayDeque<>(4);
    private final QueryBuilder<?> root;
    private List<Object> params;

    /**
     * Creates a new handler anchored to the given root query builder.
     *
     * @param root the root query builder
     */
    public TorpedoMethodHandler(QueryBuilder<?> root) {
        this.root = root;
    }

    /**
     * Associates a proxy instance with its corresponding query builder.
     *
     * @param proxy        the proxy object
     * @param queryBuilder the query builder backing the proxy
     * @return the registered query builder
     */
    public QueryBuilder<?> addQueryBuilder(Object proxy, QueryBuilder<?> queryBuilder) {
        proxyQueryBuilders.put(proxy, queryBuilder);
        return queryBuilder;
    }

    @Override
    public Object invoke(Object self, Method thisMethod, Object[] args) throws Throwable {
        if (thisMethod.getDeclaringClass().equals(TorpedoProxy.class)) {
            try {
                return thisMethod.invoke(this, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        }

        methods.addFirst(new SimpleMethodCall((TorpedoProxy) self, thisMethod));
        TorpedoMagic.setQuery((TorpedoProxy) self);

        return createReturnValue(thisMethod.getReturnType());
    }

    private <T> T createReturnValue(final Class<T> returnType) {
        if (returnType.isPrimitive()) {
            return Defaults.defaultValue(returnType);
        }
        if (shouldSkipProxy(returnType)) {
            return null;
        }
        return createLinkedProxy(returnType);
    }

    private static boolean shouldSkipProxy(Class<?> returnType) {
        if (returnType.isArray()
                || returnType.isEnum()
                || Enum.class.isAssignableFrom(returnType)
                || returnType.isRecord()
                || Modifier.isFinal(returnType.getModifiers())) {
            return true;
        }
        String pkg = returnType.getPackageName();
        return pkg.startsWith("java.") || pkg.startsWith("jakarta.") || pkg.startsWith("javax.");
    }

    private <T> T createLinkedProxy(final Class<T> returnType) {
        TorpedoInvocationHandler mh = (self, thisMethod, args) -> {
            MethodCall pollFirst = methods.pollFirst();
            LinkedMethodCall linkedMethodCall = new LinkedMethodCall(
                    pollFirst,
                    new SimpleMethodCall(pollFirst.getProxy(), thisMethod));
            methods.addFirst(linkedMethodCall);
            return createReturnValue(thisMethod.getReturnType());
        };
        return TorpedoMagic.getProxyfactoryfactory().createLinkedProxy(mh, returnType);
    }

    /**
     * Dispatches the accumulated method calls to the supplied handler.
     *
     * @param handler the query handler
     * @param <T>     the return type
     * @return the handler result
     */
    public <T> T handle(QueryHandler<T> handler) {
        return handler.handleCall(proxyQueryBuilders, methods);
    }

    /**
     * Returns the query builder associated with the given proxy.
     *
     * @param proxy the proxy instance
     * @return the backing query builder, or {@code null}
     */
    public QueryBuilder<?> getQueryBuilder(Object proxy) {
        return proxyQueryBuilders.get(proxy);
    }

    /**
     * Returns the root query builder for this handler.
     *
     * @param <T> the root entity type
     * @return the root query builder
     */
    @SuppressWarnings("unchecked")
    public <T> QueryBuilder<T> getRoot() {
        return (QueryBuilder<T>) root;
    }

    @Override
    public TorpedoMethodHandler getTorpedoMethodHandler() {
        return this;
    }

    /**
     * Returns the recorded method call deque.
     *
     * @return the deque of recorded method calls
     */
    public Deque<MethodCall> getMethods() {
        return methods;
    }

    /**
     * Records a dynamic instantiation parameter.
     *
     * @param param the parameter value
     */
    public void addParam(Object param) {
        if (params == null) {
            params = new ArrayList<>(4);
        }
        params.add(param);
    }

    /**
     * Returns and clears all recorded dynamic instantiation parameters.
     *
     * @return the recorded parameters array
     */
    public Object[] params() {
        if (params == null || params.isEmpty()) {
            return new Object[0];
        }
        Object[] array = params.toArray();
        params.clear();
        return array;
    }
}
