package dev.delusional.sync.core.provider;

import java.util.List;
import java.util.Map;

public record HttpResult(int status, String body, Map<String, List<String>> headers) {
	public HttpResult {
		headers = headers == null ? Map.of() : headers;
		body = body == null ? "" : body;
	}

	public String header(String name) {
		for (Map.Entry<String, List<String>> e : headers.entrySet()) {
			if (e.getKey() != null && e.getKey().equalsIgnoreCase(name) && !e.getValue().isEmpty()) {
				return e.getValue().get(0);
			}
		}
		return null;
	}

	public boolean ok() {
		return status >= 200 && status < 300;
	}
}
