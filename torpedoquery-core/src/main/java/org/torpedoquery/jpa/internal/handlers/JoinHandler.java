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

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.Deque;
import java.util.Map;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.MethodCall;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.query.DefaultQueryBuilder;
import org.torpedoquery.jpa.internal.utils.FieldUtils;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Abstract handler for creating JPQL association joins (including {@code fetch}).
 */
public abstract class JoinHandler<T> implements QueryHandler<T> {

    private final TorpedoMethodHandler methodHandler;
    private final Class<T> realType;
    private final boolean fetch;

    protected JoinHandler(TorpedoMethodHandler methodHandler) {
        this(methodHandler, null, false);
    }

    protected JoinHandler(TorpedoMethodHandler methodHandler, Class<T> realType) {
        this(methodHandler, realType, false);
    }

    protected JoinHandler(TorpedoMethodHandler methodHandler, Class<T> realType, boolean fetch) {
        this.methodHandler = methodHandler;
        this.realType = realType;
        this.fetch = fetch;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public T handleCall(Map<Object, QueryBuilder<?>> proxyQueryBuilders, Deque<MethodCall> methodCalls) {
        MethodCall pollFirst = methodCalls.pollFirst();

        final QueryBuilder queryImpl = proxyQueryBuilders.get(pollFirst.getProxy());
        final Method thisMethod = pollFirst.getMethod().getJavaMethod();
        Class<?> returnType = thisMethod.getReturnType();
        boolean isCollection = Collection.class.isAssignableFrom(returnType) || Map.class.isAssignableFrom(returnType);

        if (realType == null) {
            if (Collection.class.isAssignableFrom(returnType)) {
                returnType = resolveTypeArgument(thisMethod.getGenericReturnType(), 0, returnType);
            } else if (Map.class.isAssignableFrom(returnType)) {
                returnType = resolveTypeArgument(thisMethod.getGenericReturnType(), 1, returnType);
            }
        }

        Class<?> goodType = realType != null ? realType : returnType;

        T join = TorpedoMagic.getProxyfactoryfactory().createProxy(methodHandler, goodType, TorpedoProxy.class);
        final QueryBuilder queryBuilder = methodHandler.addQueryBuilder(join, new DefaultQueryBuilder<>(goodType));
        queryImpl.addJoin(createJoin(queryBuilder, FieldUtils.getFieldName(pollFirst.getMethod()), fetch, isCollection));

        return join;
    }

    private static Class<?> resolveTypeArgument(Type genericType, int index, Class<?> fallback) {
        if (genericType instanceof ParameterizedType pt) {
            Type arg = pt.getActualTypeArguments()[index];
            if (arg instanceof Class<?> clazz) {
                return clazz;
            }
            if (arg instanceof ParameterizedType nested && nested.getRawType() instanceof Class<?> raw) {
                return raw;
            }
        }
        return fallback;
    }

    protected abstract Join createJoin(QueryBuilder<?> queryBuilder, String fieldName, boolean fetch);

    protected Join createJoin(QueryBuilder<?> queryBuilder, String fieldName, boolean fetch, boolean collectionJoin) {
        return createJoin(queryBuilder, fieldName, fetch);
    }
}
