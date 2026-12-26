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

/**
 * Pure {@code java.base} property name resolver (avoids {@code java.beans.Introspector}
 * and the {@code java.desktop} module).
 */
public final class FieldUtils {

    private FieldUtils() {
    }

    /**
     * Resolves the JPQL property name corresponding to a getter or record accessor method.
     *
     * @param method the serialized method metadata
     * @return the JPQL attribute name
     */
    public static String getFieldName(SerializableMethod method) {
        String name = method.getName();

        Class<?> declaringClass = method.getDeclaringClass();
        if (declaringClass != null && declaringClass.isRecord()) {
            return name;
        }

        if (name.startsWith("get") && name.length() > 3) {
            name = name.substring(3);
        } else if (name.startsWith("is") && name.length() > 2 && isBooleanType(method.getReturnType())) {
            name = name.substring(2);
        } else {
            return name;
        }

        return decapitalize(name);
    }

    private static boolean isBooleanType(Class<?> returnType) {
        return returnType == boolean.class || returnType == Boolean.class;
    }

    /**
     * JavaBeans-compatible decapitalization without pulling in {@code java.desktop}.
     */
    public static String decapitalize(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        if (name.length() > 1 && Character.isUpperCase(name.charAt(1))
                && Character.isUpperCase(name.charAt(0))) {
            return name;
        }
        char[] chars = name.toCharArray();
        chars[0] = Character.toLowerCase(chars[0]);
        return new String(chars);
    }
}
