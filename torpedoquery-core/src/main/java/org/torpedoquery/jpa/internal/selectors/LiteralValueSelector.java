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
package org.torpedoquery.jpa.internal.selectors;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Selector backed by a bound runtime {@link ValueParameter} (used inside
 * functions such as {@code CASE WHEN}, {@code REPLACE}, {@code CONCAT}, etc.).
 *
 * @param <T> the literal value type
 */
public class LiteralValueSelector<T> implements Selector<T> {

    private static final long serialVersionUID = 1L;

    private final ValueParameter<T> parameter;

    public LiteralValueSelector(ValueParameter<T> parameter) {
        this.parameter = parameter;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return parameter.generate(incrementor);
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return new ValueParameter<>("val", value);
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        return List.of(parameter);
    }

    @Override
    public void resetAliasesAndParams() {
        parameter.resetName();
    }
}
