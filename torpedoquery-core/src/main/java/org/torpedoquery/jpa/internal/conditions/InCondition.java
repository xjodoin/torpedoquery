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

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * JPQL {@code IN} condition that safely evaluates empty collections to
 * {@code 1 = 0} without binding an invalid empty parameter list.
 *
 * @param <T> the element type
 */
public class InCondition<T> extends AbstractCondition<List<T>> {

    private static final long serialVersionUID = 1L;

    private final Selector selector;
    private final Parameter<List<T>> parameter;
    private final boolean empty;

    public InCondition(Selector selector, Parameter parameter) {
        this(selector, parameter, isEmptyParameter(parameter));
    }

    private InCondition(Selector selector, Parameter parameter, boolean empty) {
        super(selector, empty ? Collections.emptyList() : Arrays.asList(parameter));
        this.selector = selector;
        this.parameter = parameter;
        this.empty = empty;
    }

    private static boolean isEmptyParameter(Parameter<?> param) {
        return param instanceof ValueParameter<?> vp
                && vp.getValue() instanceof Collection<?> col
                && col.isEmpty();
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        if (empty) {
            return getEmptyFragment();
        }
        return selector.createQueryFragment(incrementor) + " " + getFragment() + " ( " + parameter.generate(incrementor) + " ) ";
    }

    protected String getFragment() {
        return "in";
    }

    protected String getEmptyFragment() {
        return "1 = 0";
    }
}
