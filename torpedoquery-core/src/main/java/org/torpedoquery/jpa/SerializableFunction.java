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

import java.io.Serializable;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;

import org.torpedoquery.jpa.internal.utils.FieldUtils;

/**
 * Serializable getter/accessor reference used for navigating {@code @Embeddable}
 * Java {@code record}s and {@code final} types (e.g., Kotlin classes) without
 * requiring bytecode proxying.
 *
 * @param <T> the declaring type
 * @param <R> the property type
 */
@FunctionalInterface
public interface SerializableFunction<T, R> extends java.util.function.Function<T, R>, Serializable {

    /**
     * Resolves the JPQL property name for this method reference.
     *
     * @return the JPQL attribute name
     */
    default String resolvePropertyName() {
        try {
            Method writeReplace = getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            SerializedLambda lambda = (SerializedLambda) writeReplace.invoke(this);
            String implMethodName = lambda.getImplMethodName();
            if (implMethodName.startsWith("get") && implMethodName.length() > 3) {
                return FieldUtils.decapitalize(implMethodName.substring(3));
            }
            if (implMethodName.startsWith("is") && implMethodName.length() > 2) {
                return FieldUtils.decapitalize(implMethodName.substring(2));
            }
            return implMethodName;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to resolve property name from method reference", e);
        }
    }
}
