package dev.delusional.sync.core.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class JsonTest {
	@Test
	void parsesNestedStructures() throws Exception {
		Object v = Json.parse("{\"a\": [1, 2.5, \"x\\n\\u0041\"], \"b\": {\"c\": true, \"d\": null}}");
		assertEquals(1.0, Json.arr(Json.get(v, "a")).get(0));
		assertEquals("x\nA", Json.arr(Json.get(v, "a")).get(2));
		assertEquals(Boolean.TRUE, Json.path(v, "b", "c"));
		assertNull(Json.path(v, "b", "d"));
	}

	@Test
	void caseInsensitiveLookupAndNumericStrings() throws Exception {
		Object v = Json.parse("{\"StartTime\": \"1234\"}");
		assertEquals(1234.0, Json.num(v, "starttime", -1), 0.0001);
		assertEquals("1234", Json.str(v, "StartTime"));
	}

	@Test
	void roundTripsWithEscapes() throws Exception {
		Map<String, Object> m = new java.util.LinkedHashMap<>();
		m.put("text", "квадрат \"кавычки\" \\ слэш");
		m.put("list", List.of(1, 2L, 3.5, false));
		String s = Json.write(m);
		Object back = Json.parse(s);
		assertEquals("квадрат \"кавычки\" \\ слэш", Json.str(back, "text"));
		assertEquals(3.5, Json.arr(Json.get(back, "list")).get(2));
		assertTrue(Json.writePretty(m).contains("\n"));
	}

	@Test
	void rejectsMalformed() {
		assertThrows(JsonException.class, () -> Json.parse("{\"a\": }"));
		assertThrows(JsonException.class, () -> Json.parse("[1, 2"));
		assertNull(Json.parseOrNull("nope"));
	}
}
