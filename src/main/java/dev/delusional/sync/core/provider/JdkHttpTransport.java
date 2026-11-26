package dev.delusional.sync.core.provider;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/** HTTP over the JDK client with sane timeouts and an identifying User-Agent. */
public final class JdkHttpTransport implements HttpTransport {
	public static final String USER_AGENT = "DelusionalSync/1.0 (Minecraft mod; +https://github.com/0delusionaL)";
	private static final JdkHttpTransport INSTANCE = new JdkHttpTransport();

	private final HttpClient client = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(6))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	public static JdkHttpTransport get() {
		return INSTANCE;
	}

	@Override
	public HttpResult send(HttpRequestSpec request) throws IOException, InterruptedException {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(request.url()))
				.timeout(Duration.ofSeconds(12))
				.header("User-Agent", USER_AGENT);
		for (Map.Entry<String, String> h : request.headers().entrySet()) {
			builder.header(h.getKey(), h.getValue());
		}
		if (request.body() != null) {
			builder.method(request.method(), HttpRequest.BodyPublishers.ofString(request.body(), StandardCharsets.UTF_8));
		} else {
			builder.method(request.method(), HttpRequest.BodyPublishers.noBody());
		}
		HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		return new HttpResult(response.statusCode(), response.body(), response.headers().map());
	}

	/** Downloads raw bytes (album covers). */
	public byte[] download(String url, int maxBytes) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(12))
				.header("User-Agent", USER_AGENT)
				.GET().build();
		HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
		if (response.statusCode() != 200) {
			throw new IOException("HTTP " + response.statusCode());
		}
		byte[] body = response.body();
		if (body.length > maxBytes) {
			throw new IOException("too large");
		}
		return body;
	}
}
