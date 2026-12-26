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

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.objenesis.Objenesis;
import org.objenesis.ObjenesisStd;
import org.torpedoquery.jpa.internal.TorpedoProxy;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.TypeCache;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy;
import net.bytebuddy.implementation.FieldAccessor;
import net.bytebuddy.implementation.MethodDelegation;
import net.bytebuddy.implementation.bind.annotation.AllArguments;
import net.bytebuddy.implementation.bind.annotation.Origin;
import net.bytebuddy.implementation.bind.annotation.RuntimeType;
import net.bytebuddy.implementation.bind.annotation.This;
import net.bytebuddy.matcher.ElementMatchers;

/**
 * ByteBuddy-based proxy factory with:
 * <ul>
 *     <li>Lock-free {@link ClassValue} fast path for single-entity proxies
 *         (automatically ClassLoader-leak-free)</li>
 *     <li>Weak {@link TypeCache} for arbitrary multi-interface proxies</li>
 *     <li>{@link MethodHandle} no-arg constructor fast path with Objenesis fallback</li>
 * </ul>
 */
public class ProxyFactoryFactory {

    private static final String HANDLER_FIELD = "__torpedo$handler";
    private static final Objenesis OBJENESIS = new ObjenesisStd(true);
    private static final List<Class<?>> TORPEDO_PROXY_IFACE = List.of(TorpedoProxy.class);
    private static final MethodType OBJECT_NO_ARG = MethodType.methodType(Object.class);

    private static final class CachedProxy {
        final Class<?> proxyClass;
        final MethodHandle noArgCtor;
        volatile boolean ctorFailed;

        CachedProxy(Class<?> proxyClass, MethodHandle noArgCtor) {
            this.proxyClass = proxyClass;
            this.noArgCtor = noArgCtor;
        }

        Object newInstance() {
            if (!ctorFailed && noArgCtor != null) {
                try {
                    return noArgCtor.invokeExact();
                } catch (Throwable e) {
                    ctorFailed = true;
                }
            }
            return OBJENESIS.newInstance(proxyClass);
        }
    }

    private final TypeCache<TypeCache.SimpleKey> typeCache = new TypeCache.WithInlineExpunction<>(TypeCache.Sort.WEAK);
    private final ConcurrentMap<Class<?>, CachedProxy> fallbackCtorCache = new ConcurrentHashMap<>();

    private final ClassValue<CachedProxy> entityProxyCache = new ClassValue<>() {
        @Override
        protected CachedProxy computeValue(Class<?> entityClass) {
            ClassLoader cl = resolveClassLoader(entityClass, TORPEDO_PROXY_IFACE);
            Class<?> proxyClass = generateProxyClass(entityClass, TORPEDO_PROXY_IFACE, cl);
            return buildCachedProxy(proxyClass);
        }
    };

    private final ClassValue<CachedProxy> linkedProxyCache = new ClassValue<>() {
        @Override
        protected CachedProxy computeValue(Class<?> type) {
            Class<?> superClass = type.isInterface() ? Object.class : type;
            List<Class<?>> ifaces = type.isInterface() ? List.of(type) : List.of();
            ClassLoader cl = resolveClassLoader(superClass, ifaces);
            Class<?> proxyClass = generateProxyClass(superClass, ifaces, cl);
            return buildCachedProxy(proxyClass);
        }
    };

    public interface TorpedoHandlerAware {
        void __torpedo$setHandler(TorpedoInvocationHandler handler);

        TorpedoInvocationHandler __torpedo$getHandler();
    }

    public static final class ByteBuddyInterceptor {
        private ByteBuddyInterceptor() {
        }

        @RuntimeType
        public static Object intercept(@This TorpedoHandlerAware self,
                                       @Origin Method method,
                                       @AllArguments Object[] args) throws Throwable {
            TorpedoInvocationHandler handler = self.__torpedo$getHandler();
            if (handler == null) {
                return Defaults.defaultValue(method.getReturnType());
            }
            return handler.invoke(self, method, args != null ? args : new Object[0]);
        }
    }

    /**
     * Allocation-light fast path for {@code Torpedo.from(entityClass)} and joins.
     */
    @SuppressWarnings("unchecked")
    public <T> T createEntityProxy(TorpedoInvocationHandler methodHandler, Class<T> entityClass) {
        CachedProxy cached = entityProxyCache.get(entityClass);
        Object instance = cached.newInstance();
        ((TorpedoHandlerAware) instance).__torpedo$setHandler(methodHandler);
        return (T) instance;
    }

    /**
     * Allocation-light fast path for chained getter return-type proxies.
     */
    @SuppressWarnings("unchecked")
    public <T> T createLinkedProxy(TorpedoInvocationHandler methodHandler, Class<T> returnType) {
        CachedProxy cached = linkedProxyCache.get(returnType);
        Object instance = cached.newInstance();
        ((TorpedoHandlerAware) instance).__torpedo$setHandler(methodHandler);
        return (T) instance;
    }

    /**
     * General proxy creation supporting arbitrary interfaces and at most one superclass.
     */
    @SuppressWarnings("unchecked")
    public <T> T createProxy(TorpedoInvocationHandler methodHandler, Class<?>... classes) {
        if (classes.length == 2 && classes[0] == TorpedoProxy.class && !classes[1].isInterface()) {
            return (T) createEntityProxy(methodHandler, classes[1]);
        }
        if (classes.length == 2 && classes[1] == TorpedoProxy.class && !classes[0].isInterface()) {
            return (T) createEntityProxy(methodHandler, classes[0]);
        }
        if (classes.length == 1) {
            return (T) createLinkedProxy(methodHandler, classes[0]);
        }

        List<Class<?>> interfaces = new ArrayList<>(classes.length + 1);
        Class<?> superClass = null;

        for (Class<?> clazz : classes) {
            if (clazz.isInterface()) {
                interfaces.add(clazz);
            } else {
                if (superClass != null) {
                    throw new IllegalArgumentException(
                            "You only can pass one super class; other types must be interfaces");
                }
                superClass = clazz;
            }
        }

        Class<?> effectiveSuperClass = superClass != null ? superClass : Object.class;
        ClassLoader targetClassLoader = resolveClassLoader(effectiveSuperClass, interfaces);

        List<Class<?>> cacheKeyClasses = new ArrayList<>(interfaces.size() + 1);
        cacheKeyClasses.add(effectiveSuperClass);
        cacheKeyClasses.addAll(interfaces);

        TypeCache.SimpleKey key = new TypeCache.SimpleKey(cacheKeyClasses);
        Class<?> proxyClass = typeCache.findOrInsert(targetClassLoader, key,
                () -> generateProxyClass(effectiveSuperClass, interfaces, targetClassLoader));

        CachedProxy cached = fallbackCtorCache.computeIfAbsent(proxyClass, ProxyFactoryFactory::buildCachedProxy);
        Object instance = cached.newInstance();
        ((TorpedoHandlerAware) instance).__torpedo$setHandler(methodHandler);
        return (T) instance;
    }

    private static CachedProxy buildCachedProxy(Class<?> proxyClass) {
        try {
            Constructor<?> ctor = proxyClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            MethodHandle mh = MethodHandles.lookup().unreflectConstructor(ctor).asType(OBJECT_NO_ARG);
            return new CachedProxy(proxyClass, mh);
        } catch (Exception e) {
            return new CachedProxy(proxyClass, null);
        }
    }

    private Class<?> generateProxyClass(Class<?> superClass, List<Class<?>> interfaces, ClassLoader classLoader) {
        List<Class<?>> allInterfaces = new ArrayList<>(interfaces.size() + 1);
        allInterfaces.addAll(interfaces);
        allInterfaces.add(TorpedoHandlerAware.class);

        var unloaded = new ByteBuddy()
                .subclass(superClass, ConstructorStrategy.Default.IMITATE_SUPER_CLASS_OPENING)
                .implement(allInterfaces)
                .defineField(HANDLER_FIELD, TorpedoInvocationHandler.class, Visibility.PRIVATE)
                .method(ElementMatchers.isDeclaredBy(TorpedoHandlerAware.class))
                .intercept(FieldAccessor.ofField(HANDLER_FIELD))
                .method(ElementMatchers.not(ElementMatchers.isDeclaredBy(Object.class))
                        .and(ElementMatchers.not(ElementMatchers.isDeclaredBy(TorpedoHandlerAware.class)))
                        .and(ElementMatchers.not(ElementMatchers.namedOneOf("equals", "hashCode", "toString", "finalize"))))
                .intercept(MethodDelegation.to(ByteBuddyInterceptor.class))
                .make();

        try {
            return unloaded.load(classLoader, ClassLoadingStrategy.Default.INJECTION).getLoaded();
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
            return unloaded.load(classLoader, ClassLoadingStrategy.Default.WRAPPER).getLoaded();
        }
    }

    private static ClassLoader resolveClassLoader(Class<?> superClass, List<Class<?>> interfaces) {
        ClassLoader cl = superClass.getClassLoader();
        if (cl != null) {
            return cl;
        }
        for (Class<?> iface : interfaces) {
            if (iface.getClassLoader() != null) {
                return iface.getClassLoader();
            }
        }
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        return contextLoader != null ? contextLoader : ProxyFactoryFactory.class.getClassLoader();
    }
}
