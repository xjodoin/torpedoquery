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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.query.DefaultQueryBuilder;
import org.torpedoquery.jpa.test.bo.Entity;
import org.torpedoquery.jpa.test.bo.ExtendEntity;

public class ProxyFactoryFactoryTest {

    @Test
    public void test_dont_track_object_methods() {
        ProxyFactoryFactory proxyFactoryFactory = new ProxyFactoryFactory();
        TorpedoMethodHandler handler = new TorpedoMethodHandler(new DefaultQueryBuilder<>(Entity.class));
        Entity proxy = proxyFactoryFactory.createProxy(handler, Entity.class, TorpedoProxy.class);

        proxy.toString();
        proxy.hashCode();
        proxy.equals(proxy);

        assertTrue(handler.getMethods().isEmpty());
    }

    @Test
    public void test_dont_track_object_methods_when_extends() {
        ProxyFactoryFactory proxyFactoryFactory = TorpedoMagic.getProxyfactoryfactory();
        TorpedoMethodHandler handler = new TorpedoMethodHandler(new DefaultQueryBuilder<>(ExtendEntity.class));
        ExtendEntity proxy = proxyFactoryFactory.createProxy(handler, ExtendEntity.class, TorpedoProxy.class);

        proxy.toString();
        proxy.hashCode();
        proxy.equals(proxy);

        assertTrue(handler.getMethods().isEmpty());
    }

    @Test
    public void test_factoryMustUseClassCache() {
        ProxyFactoryFactory proxyFactoryFactory = TorpedoMagic.getProxyfactoryfactory();
        TorpedoMethodHandler handler = new TorpedoMethodHandler(new DefaultQueryBuilder<>(Entity.class));
        Entity proxy1 = proxyFactoryFactory.createProxy(handler, Entity.class, TorpedoProxy.class);
        Entity proxy2 = proxyFactoryFactory.createProxy(handler, Entity.class, TorpedoProxy.class);

        assertSame(proxy1.getClass(), proxy2.getClass());
    }

    @Test
    public void test_decapitalize_without_java_desktop() {
        assertEquals("name", FieldUtils.decapitalize("Name"));
        assertEquals("URL", FieldUtils.decapitalize("URL"));
        assertEquals("a", FieldUtils.decapitalize("A"));
        assertEquals("", FieldUtils.decapitalize(""));
    }
}
