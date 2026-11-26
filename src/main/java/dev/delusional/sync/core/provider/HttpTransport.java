package dev.delusional.sync.core.provider;

import java.io.IOException;

@FunctionalInterface
public interface HttpTransport {
	HttpResult send(HttpRequestSpec request) throws IOException, InterruptedException;
}
