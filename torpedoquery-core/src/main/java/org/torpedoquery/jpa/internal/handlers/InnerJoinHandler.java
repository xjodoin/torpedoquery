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

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.Join;
import org.torpedoquery.jpa.internal.joins.InnerJoin;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Handler for {@code innerJoin} and {@code innerJoinFetch}.
 */
public class InnerJoinHandler<T> extends JoinHandler<T> {

    public InnerJoinHandler(TorpedoMethodHandler methodHandler) {
        super(methodHandler);
    }

    public InnerJoinHandler(TorpedoMethodHandler methodHandler, Class<T> realType) {
        super(methodHandler, realType);
    }

    public InnerJoinHandler(TorpedoMethodHandler methodHandler, Class<T> realType, boolean fetch) {
        super(methodHandler, realType, fetch);
    }

    public InnerJoinHandler(TorpedoMethodHandler methodHandler, boolean fetch) {
        super(methodHandler, null, fetch);
    }

    @Override
    protected Join createJoin(QueryBuilder<?> queryBuilder, String fieldName, boolean fetch) {
        return new InnerJoin(queryBuilder, fieldName, fetch);
    }

    @Override
    protected Join createJoin(QueryBuilder<?> queryBuilder, String fieldName, boolean fetch, boolean collectionJoin) {
        return new InnerJoin(queryBuilder, fieldName, fetch, collectionJoin);
    }
}
