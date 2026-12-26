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

public interface OnGoingLikeCondition {

    OnGoingLogicalCondition any(String toMatch);

    OnGoingLogicalCondition startsWith(String toMatch);

    OnGoingLogicalCondition endsWith(String toMatch);

    /**
     * Configures the JPQL {@code ESCAPE} character for this {@code LIKE} clause.
     *
     * @param escapeChar escape character (commonly {@code '\\'})
     * @return this like condition builder
     */
    default OnGoingLikeCondition escape(char escapeChar) {
        throw new UnsupportedOperationException("escape is not implemented");
    }

    /**
     * Like {@link #any(String)}, but escapes literal wildcard characters
     * ({@code %}, {@code _}, and the escape character) using {@code '\\'}.
     *
     * @param toMatch literal substring to search for
     * @return logical condition
     */
    default OnGoingLogicalCondition anyEscaped(String toMatch) {
        return escape('\\').any(escapePattern(toMatch, '\\'));
    }

    /**
     * Like {@link #startsWith(String)}, but escapes literal wildcard characters.
     *
     * @param toMatch literal prefix to search for
     * @return logical condition
     */
    default OnGoingLogicalCondition startsWithEscaped(String toMatch) {
        return escape('\\').startsWith(escapePattern(toMatch, '\\'));
    }

    /**
     * Like {@link #endsWith(String)}, but escapes literal wildcard characters.
     *
     * @param toMatch literal suffix to search for
     * @return logical condition
     */
    default OnGoingLogicalCondition endsWithEscaped(String toMatch) {
        return escape('\\').endsWith(escapePattern(toMatch, '\\'));
    }

    static String escapePattern(String input, char escapeChar) {
        if (input == null) {
            return null;
        }
        String esc = String.valueOf(escapeChar);
        return input
                .replace(esc, esc + esc)
                .replace("%", esc + "%")
                .replace("_", esc + "_");
    }
}
