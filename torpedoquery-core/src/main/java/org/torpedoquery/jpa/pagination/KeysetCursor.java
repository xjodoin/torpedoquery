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
package org.torpedoquery.jpa.pagination;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable opaque cursor representing the key values of a boundary row for
 * keyset / seek pagination. Supports URL-safe Base64 serialization with zero
 * external JSON dependencies.
 */
public final class KeysetCursor {

    private final Map<String, Object> values;

    public KeysetCursor(Map<String, Object> values) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public static KeysetCursor of(Map<String, ?> values) {
        return new KeysetCursor(new LinkedHashMap<>(values));
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    /**
     * Encodes this cursor as a URL-safe Base64 token suitable for REST/GraphQL APIs.
     *
     * @return URL-safe Base64 cursor string
     */
    public String toBase64() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (!first) {
                sb.append('\n');
            }
            first = false;
            sb.append(escape(entry.getKey())).append('\t').append(encodeTypedValue(entry.getValue()));
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Decodes a cursor produced by {@link #toBase64()}.
     *
     * @param token Base64 cursor token
     * @return decoded {@link KeysetCursor}
     */
    public static KeysetCursor fromBase64(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Cursor token must not be blank");
        }
        String raw = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
        Map<String, Object> map = new LinkedHashMap<>();
        if (!raw.isEmpty()) {
            for (String line : raw.split("\n", -1)) {
                int tab = line.indexOf('\t');
                if (tab < 0) {
                    throw new IllegalArgumentException("Malformed cursor token");
                }
                String key = unescape(line.substring(0, tab));
                Object val = decodeTypedValue(line.substring(tab + 1));
                map.put(key, val);
            }
        }
        return new KeysetCursor(map);
    }

    private static String encodeTypedValue(Object val) {
        if (val == null) return "N:";
        if (val instanceof String s) return "S:" + escape(s);
        if (val instanceof Long l) return "L:" + l;
        if (val instanceof Integer i) return "I:" + i;
        if (val instanceof Double d) return "D:" + d;
        if (val instanceof Float f) return "F:" + f;
        if (val instanceof BigDecimal bd) return "M:" + bd.toPlainString();
        if (val instanceof Boolean b) return "B:" + b;
        if (val instanceof LocalDate ld) return "LD:" + ld;
        if (val instanceof LocalDateTime ldt) return "LDT:" + ldt;
        if (val instanceof Instant ins) return "INS:" + ins;
        if (val instanceof UUID uuid) return "U:" + uuid;
        if (val instanceof Enum<?> e) return "E:" + e.getDeclaringClass().getName() + ":" + e.name();
        throw new IllegalArgumentException("Unsupported cursor value type: " + val.getClass().getName());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object decodeTypedValue(String encoded) {
        int colon = encoded.indexOf(':');
        if (colon < 0) {
            throw new IllegalArgumentException("Malformed cursor value: " + encoded);
        }
        String tag = encoded.substring(0, colon);
        String payload = encoded.substring(colon + 1);
        return switch (tag) {
            case "N" -> null;
            case "S" -> unescape(payload);
            case "L" -> Long.valueOf(payload);
            case "I" -> Integer.valueOf(payload);
            case "D" -> Double.valueOf(payload);
            case "F" -> Float.valueOf(payload);
            case "M" -> new BigDecimal(payload);
            case "B" -> Boolean.valueOf(payload);
            case "LD" -> LocalDate.parse(payload);
            case "LDT" -> LocalDateTime.parse(payload);
            case "INS" -> Instant.parse(payload);
            case "U" -> UUID.fromString(payload);
            case "E" -> {
                int sep = payload.lastIndexOf(':');
                String clsName = payload.substring(0, sep);
                String name = payload.substring(sep + 1);
                try {
                    Class<?> enumCls = Class.forName(clsName);
                    yield Enum.valueOf((Class<Enum>) enumCls, name);
                } catch (ClassNotFoundException e) {
                    throw new IllegalArgumentException("Unknown enum class in cursor: " + clsName, e);
                }
            }
            default -> throw new IllegalArgumentException("Unknown cursor type tag: " + tag);
        };
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case 't' -> out.append('\t');
                    case 'n' -> out.append('\n');
                    case '\\' -> out.append('\\');
                    default -> out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof KeysetCursor other)) return false;
        return values.equals(other.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return "KeysetCursor" + values;
    }
}
