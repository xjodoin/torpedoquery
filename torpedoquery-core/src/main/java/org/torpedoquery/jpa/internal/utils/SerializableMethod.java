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
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Objects;

/**
 * Serializable representation of a reflected {@link Method}.
 */
public class SerializableMethod implements Serializable {

    private static final long serialVersionUID = 6005610965006048446L;

    private final Class<?> declaringClass;
    private final String methodName;
    private final Class<?>[] parameterTypes;
    private final Class<?> returnType;
    private final Class<?>[] exceptionTypes;
    private final boolean isVarArgs;
    private final boolean isAbstract;

    /**
     * Creates a serializable wrapper for the given method.
     *
     * @param method the method to capture
     */
    public SerializableMethod(Method method) {
        this.declaringClass = method.getDeclaringClass();
        this.methodName = method.getName();
        this.parameterTypes = method.getParameterTypes();
        this.returnType = method.getReturnType();
        this.exceptionTypes = method.getExceptionTypes();
        this.isVarArgs = method.isVarArgs();
        this.isAbstract = (method.getModifiers() & Modifier.ABSTRACT) != 0;
    }

    /**
     * Returns the class declaring this method.
     *
     * @return the declaring class
     */
    public Class<?> getDeclaringClass() {
        return declaringClass;
    }

    /**
     * Returns the method name.
     *
     * @return the method name
     */
    public String getName() {
        return methodName;
    }

    /**
     * Returns the method return type.
     *
     * @return the return type
     */
    public Class<?> getReturnType() {
        return returnType;
    }

    /**
     * Returns the parameter types.
     *
     * @return the parameter types array
     */
    public Class<?>[] getParameterTypes() {
        return parameterTypes;
    }

    /**
     * Returns the declared exception types.
     *
     * @return the exception types array
     */
    public Class<?>[] getExceptionTypes() {
        return exceptionTypes;
    }

    /**
     * Returns whether this method accepts variable arguments.
     *
     * @return {@code true} if varargs
     */
    public boolean isVarArgs() {
        return isVarArgs;
    }

    /**
     * Returns whether this method is abstract.
     *
     * @return {@code true} if abstract
     */
    public boolean isAbstract() {
        return isAbstract;
    }

    /**
     * Resolves and returns the underlying {@link Method}.
     *
     * @return the Java reflection method
     */
    public Method getJavaMethod() {
        try {
            return declaringClass.getDeclaredMethod(methodName, parameterTypes);
        } catch (NoSuchMethodException | SecurityException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(declaringClass, methodName, returnType);
        result = 31 * result + Arrays.hashCode(parameterTypes);
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof SerializableMethod other)) {
            return false;
        }
        return Objects.equals(declaringClass, other.declaringClass)
                && Objects.equals(methodName, other.methodName)
                && Arrays.equals(parameterTypes, other.parameterTypes)
                && Objects.equals(returnType, other.returnType);
    }

    @Override
    public String toString() {
        return declaringClass.getSimpleName() + "." + methodName;
    }
}
