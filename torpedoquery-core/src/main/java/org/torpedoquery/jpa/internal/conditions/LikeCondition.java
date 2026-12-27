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
package org.torpedoquery.jpa.internal.conditions;

import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;

public class LikeCondition<T> extends SingleParameterCondition<T> {

    private static final long serialVersionUID = 1L;

    public enum Type {
        ANY {
            @Override
            public String wrap(String toMatch) {
                return "%" + toMatch + "%";
            }
        },
        STARTSWITH {
            @Override
            public String wrap(String toMatch) {
                return toMatch + "%";
            }
        },
        ENDSWITH {
            @Override
            public String wrap(String toMatch) {
                return "%" + toMatch;
            }
        },
        UNKNOW {
            @Override
            public String wrap(String toMatch) {
                return toMatch;
            }
        };

        public abstract String wrap(String toMatch);
    }

    private final Parameter<T> parameter;
    private final boolean ignoreCase;
    private final Character escapeChar;

    public LikeCondition(Selector selector, Parameter<T> parameter) {
        this(selector, parameter, false, null);
    }

    public LikeCondition(Selector selector, Parameter<T> parameter, boolean ignoreCase, Character escapeChar) {
        super(selector, parameter);
        this.parameter = parameter;
        this.ignoreCase = ignoreCase;
        this.escapeChar = escapeChar;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        String lhs = getSelector().createQueryFragment(incrementor);
        String rhs = parameter.generate(incrementor);
        if (ignoreCase) {
            lhs = "lower(" + lhs + ")";
            rhs = "lower(" + rhs + ")";
        }
        String fragment = lhs + " " + getComparator() + " " + rhs;
        if (escapeChar != null) {
            fragment += " escape '" + escapeChar + "'";
        }
        return fragment;
    }

    @Override
    protected String getComparator() {
        return "like";
    }

    public boolean isEscaped() {
        return escapeChar != null;
    }

    @Override
    public boolean hasUnescapedLike() {
        return escapeChar == null;
    }
}
