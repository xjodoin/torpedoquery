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

import java.io.Serializable;
import java.lang.reflect.Method;

/**
 * Callback interface invoked by ByteBuddy-generated TorpedoQuery proxies when
 * a recorded method is called.
 */
@FunctionalInterface
public interface TorpedoInvocationHandler extends Serializable {

    /**
     * Handles an invocation on a TorpedoQuery proxy instance.
     *
     * @param self   the proxy instance
     * @param method the invoked method
     * @param args   the method arguments (never {@code null})
     * @return the stubbed return value (e.g., default primitive, linked proxy, or {@code null})
     * @throws Throwable if invocation handling fails
     */
    Object invoke(Object self, Method method, Object[] args) throws Throwable;
}
