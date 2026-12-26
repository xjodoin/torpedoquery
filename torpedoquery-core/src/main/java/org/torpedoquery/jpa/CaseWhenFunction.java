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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.torpedoquery.jpa.internal.Condition;
import org.torpedoquery.jpa.internal.Parameter;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoMagic;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.handlers.ParameterQueryHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;

/**
 * JPQL {@code case when ... then ... else ... end} expression.
 *
 * @param <T> the result type
 */
public class CaseWhenFunction<T> implements ComparableFunction<T> {

    private static final long serialVersionUID = 1L;

    public static final class Branch implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        private final Condition condition;
        private final Selector<?> result;

        Branch(Condition condition, Selector<?> result) {
            this.condition = condition;
            this.result = result;
        }
    }

    private final TorpedoProxy proxy;
    private final List<Branch> branches;
    private final Selector<?> otherwise;

    CaseWhenFunction(TorpedoProxy proxy, List<Branch> branches, Selector<?> otherwise) {
        this.proxy = proxy;
        this.branches = new ArrayList<>(branches);
        this.otherwise = otherwise;
    }

    @Override
    public String createQueryFragment(AtomicInteger incrementor) {
        StringBuilder sb = new StringBuilder("case");
        for (Branch branch : branches) {
            sb.append(" when ").append(branch.condition.createQueryFragment(incrementor))
                    .append(" then ").append(branch.result.createQueryFragment(incrementor));
        }
        if (otherwise != null) {
            sb.append(" else ").append(otherwise.createQueryFragment(incrementor));
        }
        sb.append(" end");
        return sb.toString();
    }

    @Override
    public Object getProxy() {
        return proxy;
    }

    @Override
    public Parameter<T> generateParameter(T value) {
        return TorpedoMagic.getTorpedoMethodHandler().handle(new ParameterQueryHandler<>("case", value));
    }

    @Override
    public List<ValueParameter<?>> getValueParameters() {
        List<ValueParameter<?>> params = new ArrayList<>();
        for (Branch branch : branches) {
            params.addAll(branch.condition.getValueParameters());
            params.addAll(branch.result.getValueParameters());
        }
        if (otherwise != null) {
            params.addAll(otherwise.getValueParameters());
        }
        return params;
    }

    @Override
    public void resetAliasesAndParams() {
        for (Branch branch : branches) {
            branch.condition.resetAliasesAndParams();
            branch.result.resetAliasesAndParams();
        }
        if (otherwise != null) {
            otherwise.resetAliasesAndParams();
        }
    }
}
