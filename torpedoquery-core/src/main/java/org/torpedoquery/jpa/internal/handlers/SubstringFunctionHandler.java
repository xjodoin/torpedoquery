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

import org.torpedoquery.jpa.Function;

/**
 * Handler for JPQL {@code substring(str, start[, length])}, where
 * {@code start} is 1-based and {@code length} is the number of characters.
 */
public class SubstringFunctionHandler extends BaseFunctionHandler<String, Function<String>> {

    private static final long serialVersionUID = 1L;

    private final int start;
    private final Integer length;

    /**
     * Two-argument JPQL {@code substring(str, start)}.
     *
     * @param param string field or function
     * @param start 1-based start position
     */
    public SubstringFunctionHandler(Object param, int start) {
        super(param);
        this.start = start;
        this.length = null;
    }

    /**
     * Three-argument JPQL {@code substring(str, start, length)}.
     *
     * @param param  string field or function
     * @param start  1-based start position
     * @param length number of characters to extract
     */
    public SubstringFunctionHandler(Object param, int start, int length) {
        super(param);
        this.start = start;
        this.length = length;
    }

    @Override
    protected String getFunctionFormat() {
        return length != null
                ? "substring(%1$s," + start + "," + length + ")"
                : "substring(%1$s," + start + ")";
    }
}
