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
package org.torpedoquery.hibernate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.ComparableFunction;
import org.torpedoquery.jpa.Function;
import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * Hibernate 6/7 HQL aggregate {@code FILTER (WHERE <predicate>)} expression.
 *
 * @param <T> aggregate return type
 */
public class FilterFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    private final Function<T> aggregate;
    private final Condition predicate;

    public FilterFunction(Function<T> aggregate, Condition predicate) {
        this.aggregate = aggregate;
        this.predicate = predicate;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        return aggregate.createQueryFragment(incrementor)
                + " filter (where " + predicate.createQueryFragment(incrementor) + ")";
    }

    @Override
    public Object getProxy() {
        return aggregate.getProxy();
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("filter", value));
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        params.addAll(aggregate.getValueParameters());
        params.addAll(predicate.getValueParameters());
        return params;
    }

    @Override
    public void resetAliasesAndParams() {
        aggregate.resetAliasesAndParams();
        predicate.resetAliasesAndParams();
    }
}
