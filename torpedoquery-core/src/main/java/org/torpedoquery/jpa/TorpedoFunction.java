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

import static org.torpedoquery.jpa.internal.TorpedoMagic.getTorpedoMethodHandler;
import static org.torpedoquery.jpa.internal.TorpedoMagic.setQuery;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.torpedoquery.core.QueryBuilder;
import org.torpedoquery.jpa.internal.MethodCall;
import org.torpedoquery.jpa.internal.Selector;
import org.torpedoquery.jpa.internal.TorpedoProxy;
import org.torpedoquery.jpa.internal.functions.CoalesceFunction;
import org.torpedoquery.jpa.internal.functions.DynamicInstantiationFunction;
import org.torpedoquery.jpa.internal.functions.LiteralFunction;
import org.torpedoquery.jpa.internal.functions.MultiArgFunction;
import org.torpedoquery.jpa.internal.handlers.ArrayCallHandler;
import org.torpedoquery.jpa.internal.handlers.AscFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.AvgFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.ComparableConstantFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.ConstantFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.CustomFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.DescFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.DistinctFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.IndexFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.MathOperationHandler;
import org.torpedoquery.jpa.internal.handlers.MaxFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.MinFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.SubstringFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.SumFunctionHandler;
import org.torpedoquery.jpa.internal.handlers.ValueHandler;
import org.torpedoquery.jpa.internal.query.ValueParameter;
import org.torpedoquery.jpa.internal.selectors.LiteralValueSelector;
import org.torpedoquery.jpa.internal.selectors.ObjectSelector;
import org.torpedoquery.jpa.internal.selectors.SimpleMethodCallSelector;
import org.torpedoquery.jpa.internal.utils.Defaults;
import org.torpedoquery.jpa.internal.utils.TorpedoMethodHandler;

/**
 * Factory methods for standard Jakarta Persistence 3.1 / 3.2 JPQL functions,
 * aggregates, ordering modifiers, {@code CASE WHEN}, and dynamic instantiation.
 */
public class TorpedoFunction {

    // ---- Aggregates ----

    public static ComparableFunction<Long> count(Object object) {
        return comparableFunction("count", Long.class, object);
    }

    /**
     * Emits {@code count(1)} (useful when counting rows without referencing an entity alias).
     *
     * @return count function returning {@link Long}
     */
    public static ComparableFunction<Long> count() {
        return new LiteralFunction<>("count(1)", getTorpedoMethodHandler() != null
                ? org.torpedoquery.jpa.internal.TorpedoMagic.getQuery() : null);
    }

    // Spec-compliant SUM overloads (JPA mandates Long for integral types, Double for floating point)
    public static ComparableFunction<Long> sum(Integer number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<Long> sum(Short number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<Long> sum(Byte number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<Long> sum(Long number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<Double> sum(Double number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<Double> sum(Float number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<BigDecimal> sum(BigDecimal number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static ComparableFunction<BigInteger> sum(BigInteger number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<V> sum(Function<T> number) {
        return getTorpedoMethodHandler().handle(new SumFunctionHandler<>(number));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<V> min(T number) {
        return getTorpedoMethodHandler().handle(new MinFunctionHandler<>(number));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<V> min(Function<T> number) {
        return getTorpedoMethodHandler().handle(new MinFunctionHandler<>(number));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<V> max(T number) {
        return getTorpedoMethodHandler().handle(new MaxFunctionHandler<>(number));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<V> max(Function<T> number) {
        return getTorpedoMethodHandler().handle(new MaxFunctionHandler<>(number));
    }

    /**
     * Per Jakarta Persistence specification, {@code avg(...)} always returns {@link Double}.
     */
    public static <V, T extends Comparable<V>> ComparableFunction<Double> avg(T number) {
        return getTorpedoMethodHandler().handle(new AvgFunctionHandler<>(number));
    }

    /**
     * Per Jakarta Persistence specification, {@code avg(...)} always returns {@link Double}.
     */
    public static <V, T extends Comparable<V>> ComparableFunction<Double> avg(Function<T> number) {
        return getTorpedoMethodHandler().handle(new AvgFunctionHandler<>(number));
    }

    // ---- Conditional / Null handling ----

    @SafeVarargs
    @SuppressWarnings("unchecked")
    public static <T, E extends Function<T>> E coalesce(E... values) {
        return (E) getCoalesceFunction((Object[]) values);
    }

    @SafeVarargs
    public static <T> Function<T> coalesce(T... values) {
        return getCoalesceFunction((Object[]) values);
    }

    @SafeVarargs
    public static <T> ComparableFunction<T> coalesce(Function<T> first, T second, T... rest) {
        Object[] all = new Object[2 + rest.length];
        all[0] = first;
        all[1] = second;
        System.arraycopy(rest, 0, all, 2, rest.length);
        return getCoalesceFunction(all);
    }

    public static <T> ComparableFunction<T> coalesce(T first, Function<T> second) {
        return getCoalesceFunction(first, second);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> CoalesceFunction<T> getCoalesceFunction(Object... values) {
        final CoalesceFunction coalesceFunction = new CoalesceFunction();
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        List<Selector<?>> captured = resolveMixedArgs(handler, values, "coalesce");
        coalesceFunction.setQuery(org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
        for (Selector<?> s : captured) {
            coalesceFunction.addSelector(s);
        }
        return coalesceFunction;
    }

    public static <T> ComparableFunction<T> nullif(Object first, Object second) {
        return multiArg("nullif(%1$s, %2$s)", "nullif", first, second);
    }

    /**
     * Starts a fluent {@code case when ... then ... else ... end} expression.
     *
     * @param <T> result type
     * @return case-when builder
     */
    public static <T> CaseWhenBuilder<T> caseWhen() {
        return new CaseWhenBuilder<>();
    }

    /**
     * Starts a fluent {@code case when <condition> ...} expression.
     *
     * @param condition first {@code when} predicate
     * @param <T>       result type
     * @return case-when builder
     */
    public static <T> CaseWhenBuilder<T> caseWhen(OnGoingLogicalCondition condition) {
        return new CaseWhenBuilder<T>().when(condition);
    }

    // ---- Dynamic instantiation ----

    /**
     * Legacy dynamic instantiation helper. Prefer {@code Torpedo.selectNew(Dto.class, ...)}
     * (or {@code s.selectNew(Dto.class, ...)}) in new code — it avoids allocating dummy DTO
     * instances and works with Java {@code record} compact constructors.
     */
    public static <T> Function<T> dyn(T object) {
        final DynamicInstantiationFunction<T> dynFunction = new DynamicInstantiationFunction<>(object);
        TorpedoMethodHandler torpedoMethodHandler = getTorpedoMethodHandler();
        Object[] params = torpedoMethodHandler.params();
        torpedoMethodHandler.handle(new ArrayCallHandler(
                (ValueHandler<Void>) (proxy, queryBuilder, selector) -> {
                    dynFunction.setQuery(proxy);
                    dynFunction.addSelector(selector);
                    return null;
                },
                params));
        return dynFunction;
    }

    // ---- Entity metadata & Map functions (JPA 3.2) ----

    public static Function<Object> id(Object entity) {
        if (entity instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return function("id", Object.class, entity);
    }

    public static <V> ComparableFunction<V> id(Object entity, Class<V> idType) {
        if (entity instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return comparableFunction("id", idType, entity);
    }

    public static ComparableFunction<Object> version(Object entity) {
        if (entity instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return comparableFunction("version", Object.class, entity);
    }

    public static <V> ComparableFunction<V> version(Object entity, Class<V> versionType) {
        if (entity instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return comparableFunction("version", versionType, entity);
    }

    public static Function<Class<?>> type(Object entity) {
        if (entity instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return function("type", (Class<Class<?>>) (Class<?>) Class.class, entity);
    }

    public static <K> Function<K> key(Object mapJoin) {
        if (mapJoin instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return function("key", null, mapJoin);
    }

    public static <V> Function<V> value(Object mapJoin) {
        if (mapJoin instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return function("value", null, mapJoin);
    }

    public static <K, V> Function<Map.Entry<K, V>> entry(Object mapJoin) {
        if (mapJoin instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return function("entry", null, mapJoin);
    }

    // ---- Distinct / Constant / Index / Custom ----

    public static <T> Function<T> distinct(T object) {
        if (object instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return getTorpedoMethodHandler().handle(new DistinctFunctionHandler<>(object));
    }

    public static <T> Function<T> constant(T constant) {
        return getTorpedoMethodHandler().handle(new ConstantFunctionHandler<>(constant));
    }

    public static <V, T extends Comparable<V>> ComparableFunction<T> constant(T constant) {
        return getTorpedoMethodHandler().handle(new ComparableConstantFunctionHandler<>(constant));
    }

    public static <T> ComparableFunction<Integer> index(T object) {
        if (object instanceof TorpedoProxy tp) {
            setQuery(tp);
        }
        return getTorpedoMethodHandler().handle(new IndexFunctionHandler(object));
    }

    public static <T> Function<T> function(String name, Class<T> returnType, Object value) {
        return getTorpedoMethodHandler().handle(new CustomFunctionHandler<>(name, value));
    }

    public static <V> ComparableFunction<V> comparableFunction(String name, Class<V> returnType, Object value) {
        return getTorpedoMethodHandler().handle(new CustomFunctionHandler<>(name, value));
    }

    // ---- Order By (with JPA 3.2 NULLS FIRST / NULLS LAST) ----

    public static <T> OrderByFunction<T> asc(T object) {
        return getTorpedoMethodHandler().handle(new AscFunctionHandler<>(object));
    }

    public static <T> OrderByFunction<T> asc(Function<T> function) {
        return getTorpedoMethodHandler().handle(new AscFunctionHandler<>(function));
    }

    public static <T> OrderByFunction<T> desc(T object) {
        return getTorpedoMethodHandler().handle(new DescFunctionHandler<>(object));
    }

    public static <T> OrderByFunction<T> desc(Function<T> function) {
        return getTorpedoMethodHandler().handle(new DescFunctionHandler<>(function));
    }

    // ---- Math operations & JPA 3.1 math functions ----

    public static <T> OnGoingMathOperation<T> operation(T left) {
        return getTorpedoMethodHandler().handle(new MathOperationHandler<>(null));
    }

    public static <T> OnGoingMathOperation<T> operation(Function<T> left) {
        return getTorpedoMethodHandler().handle(new MathOperationHandler<>(left));
    }

    public static <T extends Number & Comparable<T>> ComparableFunction<T> abs(T value) {
        return comparableFunction("abs", null, value);
    }

    public static <T extends Number> ComparableFunction<T> abs(Function<T> function) {
        return comparableFunction("abs", null, function);
    }

    public static ComparableFunction<Double> sqrt(Number value) {
        return comparableFunction("sqrt", Double.class, value);
    }

    public static ComparableFunction<Double> sqrt(Function<? extends Number> function) {
        return comparableFunction("sqrt", Double.class, function);
    }

    public static ComparableFunction<Integer> mod(Integer value, int divisor) {
        return multiArg("mod(%1$s, %2$s)", "mod", value, constant(divisor));
    }

    public static ComparableFunction<Integer> mod(Function<Integer> value, int divisor) {
        return multiArg("mod(%1$s, %2$s)", "mod", value, constant(divisor));
    }

    public static <T extends Number & Comparable<T>> ComparableFunction<T> ceiling(T value) {
        return multiArg("function('ceiling', %1$s)", "ceiling", value);
    }

    public static <T extends Number> ComparableFunction<T> ceiling(Function<T> function) {
        return multiArg("function('ceiling', %1$s)", "ceiling", function);
    }

    public static <T extends Number & Comparable<T>> ComparableFunction<T> floor(T value) {
        return multiArg("function('floor', %1$s)", "floor", value);
    }

    public static <T extends Number> ComparableFunction<T> floor(Function<T> function) {
        return multiArg("function('floor', %1$s)", "floor", function);
    }

    public static <T extends Number & Comparable<T>> ComparableFunction<T> round(T value, int scale) {
        return multiArg("round(%1$s, %2$s)", "round", value, constant(scale));
    }

    public static <T extends Number> ComparableFunction<T> round(Function<T> function, int scale) {
        return multiArg("round(%1$s, %2$s)", "round", function, constant(scale));
    }

    public static ComparableFunction<Double> power(Number base, Number exponent) {
        return multiArg("power(%1$s, %2$s)", "power", base, exponent);
    }

    public static ComparableFunction<Double> power(Function<? extends Number> base, Number exponent) {
        return multiArg("power(%1$s, %2$s)", "power", base, exponent);
    }

    public static ComparableFunction<Double> exp(Number value) {
        return comparableFunction("exp", Double.class, value);
    }

    public static ComparableFunction<Double> ln(Number value) {
        return comparableFunction("ln", Double.class, value);
    }

    public static ComparableFunction<Integer> sign(Number value) {
        return comparableFunction("sign", Integer.class, value);
    }

    // ---- String functions (JPA 3.1 / 3.2) ----

    public static Function<String> trim(String field) {
        return function("trim", String.class, field);
    }

    public static Function<String> trim(Function<String> function) {
        return function("trim", String.class, function);
    }

    public static Function<String> lower(String field) {
        return function("lower", String.class, field);
    }

    public static Function<String> lower(Function<String> function) {
        return function("lower", String.class, function);
    }

    public static Function<String> upper(String field) {
        return function("upper", String.class, field);
    }

    public static Function<String> upper(Function<String> function) {
        return function("upper", String.class, function);
    }

    public static ComparableFunction<Integer> length(String field) {
        return comparableFunction("length", Integer.class, field);
    }

    public static ComparableFunction<Integer> length(Function<String> function) {
        return comparableFunction("length", Integer.class, function);
    }

    /**
     * JPQL {@code substring(str, start)} (1-based start position).
     */
    public static Function<String> substring(String param, int start) {
        return getTorpedoMethodHandler().handle(new SubstringFunctionHandler(param, start));
    }

    /**
     * JPQL {@code substring(str, start)} (1-based start position).
     */
    public static Function<String> substring(Function<String> param, int start) {
        return getTorpedoMethodHandler().handle(new SubstringFunctionHandler(param, start));
    }

    /**
     * JPQL {@code substring(str, start, length)} (1-based start position and character count).
     */
    public static Function<String> substring(String param, int start, int length) {
        return getTorpedoMethodHandler().handle(new SubstringFunctionHandler(param, start, length));
    }

    /**
     * JPQL {@code substring(str, start, length)} (1-based start position and character count).
     */
    public static Function<String> substring(Function<String> param, int start, int length) {
        return getTorpedoMethodHandler().handle(new SubstringFunctionHandler(param, start, length));
    }

    /**
     * JPQL {@code concat(a, b, ...)} supporting fields, functions, and literal strings.
     */
    public static Function<String> concat(Object... values) {
        StringBuilder fmt = new StringBuilder("concat(");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                fmt.append(", ");
            }
            fmt.append('%').append(i + 1).append("$s");
        }
        fmt.append(')');
        return multiArg(fmt.toString(), "concat", values);
    }

    public static Function<String> left(String field, int length) {
        return multiArg("left(%1$s, %2$s)", "left", field, constant(length));
    }

    public static Function<String> left(Function<String> function, int length) {
        return multiArg("left(%1$s, %2$s)", "left", function, constant(length));
    }

    public static Function<String> right(String field, int length) {
        return multiArg("right(%1$s, %2$s)", "right", field, constant(length));
    }

    public static Function<String> right(Function<String> function, int length) {
        return multiArg("right(%1$s, %2$s)", "right", function, constant(length));
    }

    public static Function<String> replace(String field, String target, String replacement) {
        return multiArg("replace(%1$s, %2$s, %3$s)", "replace", field, target, replacement);
    }

    public static Function<String> replace(Function<String> function, String target, String replacement) {
        return multiArg("replace(%1$s, %2$s, %3$s)", "replace", function, target, replacement);
    }

    public static ComparableFunction<Integer> locate(String search, String field) {
        return multiArg("locate(%1$s, %2$s)", "locate", search, field);
    }

    public static ComparableFunction<Integer> locate(String search, Function<String> function) {
        return multiArg("locate(%1$s, %2$s)", "locate", search, function);
    }

    // ---- Date/Time functions (JPA 3.1 / 3.2 java.time) ----

    public static ComparableFunction<Integer> extract(DateTimeField field, Object temporalExpr) {
        return multiArg("extract(" + field.getJpqlKeyword() + " from %1$s)", "extract", temporalExpr);
    }

    public static ComparableFunction<java.time.chrono.ChronoLocalDate> localDate() {
        return new LiteralFunction<>("local date", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    public static ComparableFunction<LocalTime> localTime() {
        return new LiteralFunction<>("local time", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    public static ComparableFunction<LocalDateTime> localDateTime() {
        return new LiteralFunction<>("local datetime", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    public static ComparableFunction<java.sql.Date> currentDate() {
        return new LiteralFunction<>("current_date", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    public static ComparableFunction<java.sql.Time> currentTime() {
        return new LiteralFunction<>("current_time", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    public static ComparableFunction<java.sql.Timestamp> currentTimestamp() {
        return new LiteralFunction<>("current_timestamp", org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    // ---- CAST (JPA 3.2) ----

    public static <R> ComparableFunction<R> cast(Object expression, Class<R> targetType) {
        String jpqlType = resolveJpqlCastType(targetType);
        return multiArg("cast(%1$s as " + jpqlType + ")", "cast", expression);
    }

    private static String resolveJpqlCastType(Class<?> targetType) {
        if (targetType == String.class) {
            return "String";
        }
        if (targetType == Integer.class || targetType == int.class) {
            return "Integer";
        }
        if (targetType == Long.class || targetType == long.class) {
            return "Long";
        }
        if (targetType == Double.class || targetType == double.class) {
            return "Double";
        }
        if (targetType == Float.class || targetType == float.class) {
            return "Float";
        }
        if (targetType == BigDecimal.class) {
            return "BigDecimal";
        }
        if (targetType == BigInteger.class) {
            return "BigInteger";
        }
        if (targetType == Boolean.class || targetType == boolean.class) {
            return "Boolean";
        }
        if (targetType == LocalDate.class) {
            return "LocalDate";
        }
        if (targetType == LocalTime.class) {
            return "LocalTime";
        }
        if (targetType == LocalDateTime.class) {
            return "LocalDateTime";
        }
        return targetType.getSimpleName();
    }

    // ---- Internal mixed-argument resolver ----

    private static <T> MultiArgFunction<T> multiArg(String format, String paramPrefix, Object... args) {
        TorpedoMethodHandler handler = getTorpedoMethodHandler();
        List<Selector<?>> selectors = resolveMixedArgs(handler, args, paramPrefix);
        return new MultiArgFunction<>(format, selectors, org.torpedoquery.jpa.internal.TorpedoMagic.getQuery());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<Selector<?>> resolveMixedArgs(TorpedoMethodHandler handler, Object[] args, String paramPrefix) {
        List<Selector<?>> selectors = new ArrayList<>(args.length);
        if (handler == null) {
            for (Object arg : args) {
                if (arg instanceof Selector<?> s) {
                    selectors.add(s);
                } else {
                    selectors.add(new LiteralValueSelector<>(new ValueParameter<>(paramPrefix, arg)));
                }
            }
            return selectors;
        }

        Deque<MethodCall> methods = handler.getMethods();

        // Count placeholder args (nulls or primitive defaults) belonging to THIS function call.
        // Because Java evaluates outer select(...) args left-to-right before entering nested
        // function calls, the calls for THIS function are the most recent entries at the HEAD
        // of the LIFO deque — NOT the oldest entries at the tail!
        int placeholderCount = 0;
        for (Object arg : args) {
            if (isMethodCallCandidate(arg)) {
                placeholderCount++;
            }
        }

        // Snapshot up to placeholderCount most recent calls in left-to-right evaluation order.
        List<MethodCall> pendingCalls = new ArrayList<>();
        Iterator<MethodCall> headIter = methods.iterator();
        while (headIter.hasNext() && pendingCalls.size() < placeholderCount) {
            pendingCalls.add(0, headIter.next());
        }

        int callIdx = 0;
        for (Object arg : args) {
            if (arg instanceof Query<?> q) {
                selectors.add(q);
            } else if (arg instanceof Function<?> fn) {
                selectors.add(fn);
            } else if (arg instanceof TorpedoProxy tp) {
                QueryBuilder<?> qb = tp.getTorpedoMethodHandler().getQueryBuilder(tp);
                selectors.add(new ObjectSelector<>(qb));
            } else if (arg == null && callIdx < pendingCalls.size()) {
                MethodCall mc = pendingCalls.get(callIdx++);
                methods.remove(mc);
                QueryBuilder<?> qb = handler.getQueryBuilder(mc.getProxy());
                selectors.add(new SimpleMethodCallSelector<>(qb, mc));
            } else if (callIdx < pendingCalls.size() && isDefaultPrimitiveMatch(arg, pendingCalls.get(callIdx))) {
                MethodCall mc = pendingCalls.get(callIdx++);
                methods.remove(mc);
                QueryBuilder<?> qb = handler.getQueryBuilder(mc.getProxy());
                selectors.add(new SimpleMethodCallSelector<>(qb, mc));
            } else {
                selectors.add(new LiteralValueSelector<>(new ValueParameter<>(paramPrefix, arg)));
            }
        }
        return selectors;
    }

    private static boolean isMethodCallCandidate(Object arg) {
        if (arg instanceof Query<?> || arg instanceof Function<?> || arg instanceof TorpedoProxy) {
            return false;
        }
        if (arg == null) {
            return true;
        }
        return arg.equals(0) || arg.equals(0L) || arg.equals(0.0) || arg.equals(0f)
                || arg.equals(false) || arg.equals('\0');
    }

    private static boolean isDefaultPrimitiveMatch(Object arg, MethodCall call) {
        Class<?> rt = call.getMethod().getReturnType();
        return rt.isPrimitive() && arg != null && arg.equals(Defaults.defaultValue(rt));
    }
}
