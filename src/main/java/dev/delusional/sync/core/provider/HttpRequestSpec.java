package dev.delusional.sync.core.provider;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

public record HttpRequestSpec(String method, String url, Map<String, String> headers, String body) {
	public HttpRequestSpec {
		headers = headers == null ? Map.of() : Map.copyOf(headers);
	}

	public static HttpRequestSpec get(String url, Map<String, String> headers) {
		return new HttpRequestSpec("GET", url, headers, null);
	}

	public static HttpRequestSpec postForm(String url, Map<String, String> form, Map<String, String> headers) {
		Map<String, String> h = new LinkedHashMap<>(headers == null ? Map.of() : headers);
		h.put("Content-Type", "application/x-www-form-urlencoded");
		return new HttpRequestSpec("POST", url, h, formEncode(form));
	}

	public static String formEncode(Map<String, String> params) {
		StringJoiner joiner = new StringJoiner("&");
		for (Map.Entry<String, String> e : params.entrySet()) {
			if (e.getValue() == null) {
				continue;
			}
			joiner.add(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
		}
		return joiner.toString();
	}
}
