package dev.delusional.sync.core.spotify;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** One-shot HTTP listener on 127.0.0.1 that receives Spotify's OAuth redirect. */
final class LoopbackCallbackServer implements AutoCloseable {
	private final ServerSocket server;
	private final CompletableFuture<Map<String, String>> result = new CompletableFuture<>();

	LoopbackCallbackServer(int port) throws IOException {
		server = new ServerSocket();
		server.setReuseAddress(true);
		server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 4);
		Thread thread = new Thread(this::run, "DelusionalSync-OAuth");
		thread.setDaemon(true);
		thread.start();
	}

	CompletableFuture<Map<String, String>> result() {
		return result;
	}

	private void run() {
		while (!result.isDone() && !server.isClosed()) {
			try (Socket socket = server.accept()) {
				socket.setSoTimeout(5000);
				String requestLine = readLine(socket.getInputStream());
				if (requestLine == null || !requestLine.startsWith("GET ")) {
					continue;
				}
				String target = requestLine.split(" ")[1];
				if (!target.startsWith("/callback")) {
					respond(socket.getOutputStream(), "404 Not Found", "Not found");
					continue;
				}
				Map<String, String> query = parseQuery(target.contains("?") ? target.substring(target.indexOf('?') + 1) : "");
				boolean ok = query.containsKey("code");
				respond(socket.getOutputStream(), "200 OK", ok
						? "<h2>Готово! Можно вернуться в Minecraft.</h2><p>Delusional Sync подключён к Spotify.</p>"
						: "<h2>Вход отменён</h2><p>" + escape(query.getOrDefault("error", "")) + "</p>");
				result.complete(query);
			} catch (IOException e) {
				if (server.isClosed()) {
					return;
				}
			}
		}
	}

	private static String readLine(InputStream in) throws IOException {
		StringBuilder sb = new StringBuilder();
		int b;
		while ((b = in.read()) >= 0 && sb.length() < 8192) {
			if (b == '\n') {
				break;
			}
			if (b != '\r') {
				sb.append((char) b);
			}
		}
		return sb.isEmpty() ? null : sb.toString();
	}

	private static void respond(OutputStream out, String status, String html) throws IOException {
		byte[] body = ("<!doctype html><meta charset=utf-8><body style='font-family:sans-serif;background:#111;color:#eee;padding:40px'>"
				+ html + "</body>").getBytes(StandardCharsets.UTF_8);
		out.write(("HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length
				+ "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
		out.write(body);
		out.flush();
	}

	private static Map<String, String> parseQuery(String query) {
		Map<String, String> out = new LinkedHashMap<>();
		for (String pair : query.split("&")) {
			int eq = pair.indexOf('=');
			if (eq > 0) {
				out.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
			}
		}
		return out;
	}

	private static String escape(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	@Override
	public void close() {
		try {
			server.close();
		} catch (IOException ignored) {
			// closing
		}
		result.complete(Map.of());
	}
}
