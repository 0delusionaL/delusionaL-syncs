package dev.delusional.sync.core.json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiny dependency-free JSON reader/writer. Objects become {@link LinkedHashMap}, arrays {@link ArrayList},
 * numbers {@link Double}, plus String/Boolean/null. Kept small on purpose so the core can be tested
 * without Minecraft or third-party jars.
 */
public final class Json {
	private Json() {
	}

	public static Object parse(String text) throws JsonException {
		if (text == null) {
			throw new JsonException("null input");
		}
		Reader reader = new Reader(text);
		reader.skipWhitespace();
		Object value = reader.readValue(0);
		reader.skipWhitespace();
		if (!reader.atEnd()) {
			throw reader.error("trailing characters");
		}
		return value;
	}

	/** Parses and never throws: returns {@code null} for malformed input. */
	public static Object parseOrNull(String text) {
		try {
			return parse(text);
		} catch (JsonException e) {
			return null;
		}
	}

	public static String write(Object value) {
		StringBuilder sb = new StringBuilder();
		writeValue(sb, value, -1, 0);
		return sb.toString();
	}

	public static String writePretty(Object value) {
		StringBuilder sb = new StringBuilder();
		writeValue(sb, value, 2, 0);
		return sb.toString();
	}

	// ----------------------------------------------------------------- accessors

	@SuppressWarnings("unchecked")
	public static Map<String, Object> obj(Object value) {
		return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
	}

	@SuppressWarnings("unchecked")
	public static List<Object> arr(Object value) {
		return value instanceof List<?> list ? (List<Object>) list : Collections.emptyList();
	}

	/** Case-insensitive field lookup (APIs are not always consistent about casing). */
	public static Object get(Object object, String key) {
		Map<String, Object> map = obj(object);
		if (map == null) {
			return null;
		}
		Object direct = map.get(key);
		if (direct != null) {
			return direct;
		}
		for (Map.Entry<String, Object> entry : map.entrySet()) {
			if (entry.getKey().equalsIgnoreCase(key)) {
				return entry.getValue();
			}
		}
		return null;
	}

	public static Object path(Object root, String... keys) {
		Object current = root;
		for (String key : keys) {
			current = get(current, key);
			if (current == null) {
				return null;
			}
		}
		return current;
	}

	public static String str(Object object, String key) {
		Object value = get(object, key);
		if (value == null) {
			return null;
		}
		if (value instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) {
			return Long.toString(d.longValue());
		}
		return value.toString();
	}

	public static double num(Object object, String key, double fallback) {
		return asDouble(get(object, key), fallback);
	}

	public static boolean bool(Object object, String key, boolean fallback) {
		Object value = get(object, key);
		if (value instanceof Boolean b) {
			return b;
		}
		if (value instanceof String s) {
			if (s.equalsIgnoreCase("true")) {
				return true;
			}
			if (s.equalsIgnoreCase("false")) {
				return false;
			}
		}
		return fallback;
	}

	/** Accepts numbers and numeric strings (Spotify sends times as strings). */
	public static double asDouble(Object value, double fallback) {
		if (value instanceof Number n) {
			return n.doubleValue();
		}
		if (value instanceof String s) {
			try {
				return Double.parseDouble(s.trim());
			} catch (NumberFormatException ignored) {
				return fallback;
			}
		}
		return fallback;
	}

	// ----------------------------------------------------------------- writer

	private static void writeValue(StringBuilder sb, Object value, int indent, int depth) {
		if (value == null) {
			sb.append("null");
		} else if (value instanceof String s) {
			writeString(sb, s);
		} else if (value instanceof Boolean b) {
			sb.append(b ? "true" : "false");
		} else if (value instanceof Number n) {
			writeNumber(sb, n);
		} else if (value instanceof Map<?, ?> map) {
			sb.append('{');
			boolean first = true;
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				newline(sb, indent, depth + 1);
				writeString(sb, String.valueOf(entry.getKey()));
				sb.append(indent >= 0 ? ": " : ":");
				writeValue(sb, entry.getValue(), indent, depth + 1);
			}
			if (!map.isEmpty()) {
				newline(sb, indent, depth);
			}
			sb.append('}');
		} else if (value instanceof Iterable<?> iterable) {
			sb.append('[');
			boolean first = true;
			boolean any = false;
			for (Object item : iterable) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				any = true;
				newline(sb, indent, depth + 1);
				writeValue(sb, item, indent, depth + 1);
			}
			if (any) {
				newline(sb, indent, depth);
			}
			sb.append(']');
		} else if (value instanceof Enum<?> e) {
			writeString(sb, e.name());
		} else {
			writeString(sb, value.toString());
		}
	}

	private static void newline(StringBuilder sb, int indent, int depth) {
		if (indent < 0) {
			return;
		}
		sb.append('\n');
		for (int i = 0; i < indent * depth; i++) {
			sb.append(' ');
		}
	}

	private static void writeNumber(StringBuilder sb, Number n) {
		double d = n.doubleValue();
		if (Double.isNaN(d) || Double.isInfinite(d)) {
			sb.append('0');
		} else if (n instanceof Integer || n instanceof Long || n instanceof Short || n instanceof Byte) {
			sb.append(n.longValue());
		} else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
			sb.append((long) d);
		} else {
			sb.append(d);
		}
	}

	private static void writeString(StringBuilder sb, String s) {
		sb.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				case '\b' -> sb.append("\\b");
				case '\f' -> sb.append("\\f");
				default -> {
					if (c < 0x20 || c == ' ' || c == ' ') {
						sb.append(String.format("\\u%04x", (int) c));
					} else {
						sb.append(c);
					}
				}
			}
		}
		sb.append('"');
	}

	// ----------------------------------------------------------------- reader

	private static final class Reader {
		private static final int MAX_DEPTH = 256;
		private final String text;
		private int pos;

		Reader(String text) {
			this.text = text;
		}

		boolean atEnd() {
			return pos >= text.length();
		}

		JsonException error(String message) {
			return new JsonException(message + " at position " + pos);
		}

		void skipWhitespace() {
			while (pos < text.length()) {
				char c = text.charAt(pos);
				if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '﻿') {
					pos++;
				} else {
					break;
				}
			}
		}

		Object readValue(int depth) throws JsonException {
			if (depth > MAX_DEPTH) {
				throw error("nesting too deep");
			}
			if (atEnd()) {
				throw error("unexpected end");
			}
			char c = text.charAt(pos);
			switch (c) {
				case '{':
					return readObject(depth);
				case '[':
					return readArray(depth);
				case '"':
					return readString();
				case 't':
					expectWord("true");
					return Boolean.TRUE;
				case 'f':
					expectWord("false");
					return Boolean.FALSE;
				case 'n':
					expectWord("null");
					return null;
				default:
					if (c == '-' || (c >= '0' && c <= '9')) {
						return readNumber();
					}
					throw error("unexpected character '" + c + "'");
			}
		}

		void expectWord(String word) throws JsonException {
			if (!text.startsWith(word, pos)) {
				throw error("expected " + word);
			}
			pos += word.length();
		}

		Map<String, Object> readObject(int depth) throws JsonException {
			Map<String, Object> map = new LinkedHashMap<>();
			pos++; // {
			skipWhitespace();
			if (!atEnd() && text.charAt(pos) == '}') {
				pos++;
				return map;
			}
			while (true) {
				skipWhitespace();
				if (atEnd() || text.charAt(pos) != '"') {
					throw error("expected key");
				}
				String key = readString();
				skipWhitespace();
				if (atEnd() || text.charAt(pos) != ':') {
					throw error("expected ':'");
				}
				pos++;
				skipWhitespace();
				map.put(key, readValue(depth + 1));
				skipWhitespace();
				if (atEnd()) {
					throw error("unterminated object");
				}
				char c = text.charAt(pos++);
				if (c == '}') {
					return map;
				}
				if (c != ',') {
					throw error("expected ',' or '}'");
				}
			}
		}

		List<Object> readArray(int depth) throws JsonException {
			List<Object> list = new ArrayList<>();
			pos++; // [
			skipWhitespace();
			if (!atEnd() && text.charAt(pos) == ']') {
				pos++;
				return list;
			}
			while (true) {
				skipWhitespace();
				list.add(readValue(depth + 1));
				skipWhitespace();
				if (atEnd()) {
					throw error("unterminated array");
				}
				char c = text.charAt(pos++);
				if (c == ']') {
					return list;
				}
				if (c != ',') {
					throw error("expected ',' or ']'");
				}
			}
		}

		String readString() throws JsonException {
			pos++; // opening quote
			StringBuilder sb = new StringBuilder();
			while (true) {
				if (atEnd()) {
					throw error("unterminated string");
				}
				char c = text.charAt(pos++);
				if (c == '"') {
					return sb.toString();
				}
				if (c != '\\') {
					sb.append(c);
					continue;
				}
				if (atEnd()) {
					throw error("bad escape");
				}
				char e = text.charAt(pos++);
				switch (e) {
					case '"' -> sb.append('"');
					case '\\' -> sb.append('\\');
					case '/' -> sb.append('/');
					case 'b' -> sb.append('\b');
					case 'f' -> sb.append('\f');
					case 'n' -> sb.append('\n');
					case 'r' -> sb.append('\r');
					case 't' -> sb.append('\t');
					case 'u' -> {
						if (pos + 4 > text.length()) {
							throw error("bad unicode escape");
						}
						try {
							sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
						} catch (NumberFormatException ex) {
							throw error("bad unicode escape");
						}
						pos += 4;
					}
					default -> throw error("bad escape \\" + e);
				}
			}
		}

		Double readNumber() throws JsonException {
			int start = pos;
			if (text.charAt(pos) == '-') {
				pos++;
			}
			while (pos < text.length()) {
				char c = text.charAt(pos);
				if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
					pos++;
				} else {
					break;
				}
			}
			try {
				return Double.parseDouble(text.substring(start, pos));
			} catch (NumberFormatException e) {
				throw error("bad number");
			}
		}
	}
}
