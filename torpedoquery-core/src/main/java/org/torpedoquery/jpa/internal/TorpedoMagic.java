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
package org.torpedoquery.jpa.internal;

import java.util.concurrent.atomic.AtomicReference;

import org.torpedoquery.core.QueryBuilderFactory;
import org.torpedoquery.jpa.internal.utils.ProxyFactoryFactory;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Internal coordination registry holding the current thread's active proxy
 * reference and the shared ByteBuddy proxy factory.
 */
public final class TorpedoMagic {

    private static final ThreadLocal<TorpedoProxy> query = new ThreadLocal<>();
    private static final ThreadLocal<Integer> sessionDepth = ThreadLocal.withInitial(() -> 0);
    private static final AtomicReference<QueryBuilderFactory> factory = new AtomicReference<>(
            new DefaultQueryBuilderFactory());
    private static final ProxyFactoryFactory proxyFactoryFactory = new ProxyFactoryFactory();

    private TorpedoMagic() {
    }

    /**
     * Sets the active proxy for the current thread, or removes the entry when
     * {@code null} is supplied (preventing {@link ThreadLocal} leaks).
     *
     * @param activeQuery the active proxy or {@code null}
     */
    public static void setQuery(TorpedoProxy activeQuery) {
        if (activeQuery == null) {
            query.remove();
        } else {
            query.set(activeQuery);
        }
    }

    /**
     * Returns the current thread's active proxy (used when nesting scoped sessions).
     *
     * @return the active proxy, or {@code null}
     */
    public static TorpedoProxy getQuery() {
        return query.get();
    }

    /**
     * Removes the active proxy entry from the current thread's {@link ThreadLocal}.
     */
    public static void clear() {
        query.remove();
    }

    /**
     * Marks entry into an explicit scoped {@code TorpedoSession}.
     */
    public static void enterSession() {
        sessionDepth.set(sessionDepth.get() + 1);
    }

    /**
     * Marks exit from an explicit scoped {@code TorpedoSession}.
     */
    public static void exitSession() {
        int next = sessionDepth.get() - 1;
        if (next <= 0) {
            sessionDepth.remove();
        } else {
            sessionDepth.set(next);
        }
    }

    /**
     * Returns {@code true} if the current thread is inside an explicit scoped session.
     *
     * @return {@code true} when inside a scoped session
     */
    public static boolean isInSession() {
        return sessionDepth.get() > 0;
    }

    /**
     * Returns the method handler backing {@code obj}, falling back to the
     * current thread's active proxy handler.
     *
     * @param obj a proxy or value object
     * @return the active {@link TorpedoMethodHandler}, or {@code null}
     */
    public static TorpedoMethodHandler getTorpedoMethodHandler(Object obj) {
        if (obj instanceof TorpedoProxy proxy) {
            return proxy.getTorpedoMethodHandler();
        }
        return getTorpedoMethodHandler();
    }

    /**
     * Returns the method handler for the current thread's active proxy.
     *
     * @return the active {@link TorpedoMethodHandler}, or {@code null}
     */
    public static TorpedoMethodHandler getTorpedoMethodHandler() {
        TorpedoProxy internalQuery = query.get();
        return internalQuery != null ? internalQuery.getTorpedoMethodHandler() : null;
    }

    /**
     * Returns the configured {@link QueryBuilderFactory}.
     *
     * @return the query builder factory
     */
    public static QueryBuilderFactory getQueryBuilderFactory() {
        return factory.get();
    }

    /**
     * Overrides the {@link QueryBuilderFactory}.
     *
     * @param queryBuilderFactory the factory to install
     */
    public static void setup(QueryBuilderFactory queryBuilderFactory) {
        factory.set(queryBuilderFactory);
    }

    /**
     * Returns the shared ByteBuddy {@link ProxyFactoryFactory}.
     *
     * @return the proxy factory
     */
    public static ProxyFactoryFactory getProxyfactoryfactory() {
        return proxyFactoryFactory;
    }
}
