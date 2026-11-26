package dev.delusional.sync.core.bridge;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.provider.TrackInfo;

/**
 * Local WebSocket server ({@code ws://127.0.0.1:<port>}) for the Spicetify plugin
 * {@code delusional_sync_searcher}. Only connections from the Spotify app (or without an Origin) are
 * accepted, so random web pages cannot talk to it.
 */
public final class BridgeServer implements AutoCloseable {
	public static final int PROTOCOL = 1;
	private static final List<String> ALLOWED_ORIGINS = List.of("https://xpui.app.spotify.com", "https://open.spotify.com");
	private static final int READ_TIMEOUT_MS = 20_000;
	private static final long IDLE_LIMIT_MS = 45_000;

	public interface Listener {
		void onState(PlaybackState state);

		void onConnected(String pluginVersion);

		void onDisconnected();
	}

	private final int port;
	private final Listener listener;
	private final Consumer<String> log;
	private final AtomicInteger requestIds = new AtomicInteger(1);
	private final Map<Integer, CompletableFuture<Object>> pending = new ConcurrentHashMap<>();
	private volatile ServerSocket serverSocket;
	private volatile Connection current;
	private volatile boolean closed;

	public BridgeServer(int port, Listener listener, Consumer<String> log) {
		this.port = port;
		this.listener = listener;
		this.log = log;
	}

	public void start() throws IOException {
		ServerSocket socket = new ServerSocket();
		socket.setReuseAddress(true);
		socket.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 4);
		serverSocket = socket;
		Thread acceptor = new Thread(this::acceptLoop, "DelusionalSync-Bridge");
		acceptor.setDaemon(true);
		acceptor.start();
		log.accept("мост запущен на ws://127.0.0.1:" + port);
	}

	public int port() {
		return port;
	}

	public boolean isConnected() {
		Connection c = current;
		return c != null && c.handshaken && !c.socket.isClosed();
	}

	public String pluginVersion() {
		Connection c = current;
		return c == null ? null : c.pluginVersion;
	}

	public long lastMessageMs() {
		Connection c = current;
		return c == null ? 0 : c.lastMessageMs;
	}

	/** Asks the plugin for Spotify's own lyrics. Returns {@code null} when no plugin is connected. */
	public CompletableFuture<Object> requestSpotifyLyrics(String trackId) {
		Connection c = current;
		if (c == null || !c.handshaken) {
			return null;
		}
		int id = requestIds.getAndIncrement();
		CompletableFuture<Object> future = new CompletableFuture<>();
		pending.put(id, future);
		Map<String, Object> msg = new LinkedHashMap<>();
		msg.put("type", "getSpotifyLyrics");
		msg.put("requestId", id);
		msg.put("trackId", trackId);
		if (!c.send(Json.write(msg))) {
			pending.remove(id);
			return null;
		}
		future.whenComplete((v, e) -> pending.remove(id));
		return future;
	}

	private void acceptLoop() {
		while (!closed) {
			try {
				Socket socket = serverSocket.accept();
				socket.setTcpNoDelay(true);
				socket.setSoTimeout(READ_TIMEOUT_MS);
				Thread handler = new Thread(() -> handle(socket), "DelusionalSync-Bridge-Client");
				handler.setDaemon(true);
				handler.start();
			} catch (IOException e) {
				if (!closed) {
					log.accept("ошибка моста: " + e.getMessage());
				}
			}
		}
	}

	private void handle(Socket socket) {
		Connection connection = new Connection(socket);
		try (socket) {
			InputStream in = new BufferedInputStream(socket.getInputStream());
			OutputStream out = socket.getOutputStream();
			Map<String, String> headers = readHttpHeaders(in);
			if (headers == null) {
				return;
			}
			String upgrade = headers.getOrDefault("upgrade", "");
			if (!upgrade.equalsIgnoreCase("websocket")) {
				writeHttp(out, "200 OK", "Delusional Sync bridge is running. Connect with the Spicetify plugin delusional_sync_searcher.");
				return;
			}
			String origin = headers.get("origin");
			if (origin != null && !origin.isBlank() && !origin.equals("null") && !ALLOWED_ORIGINS.contains(origin.trim())) {
				writeHttp(out, "403 Forbidden", "origin not allowed");
				log.accept("отклонено подключение с " + origin);
				return;
			}
			String key = headers.get("sec-websocket-key");
			if (key == null) {
				writeHttp(out, "400 Bad Request", "missing key");
				return;
			}
			String response = "HTTP/1.1 101 Switching Protocols\r\n"
					+ "Upgrade: websocket\r\n"
					+ "Connection: Upgrade\r\n"
					+ "Sec-WebSocket-Accept: " + WebSocketCodec.acceptKey(key) + "\r\n\r\n";
			out.write(response.getBytes(StandardCharsets.US_ASCII));
			out.flush();
			connection.out = out;

			Connection previous = current;
			current = connection;
			if (previous != null) {
				previous.closeQuietly();
			}
			readLoop(connection, in);
		} catch (IOException e) {
			// connection dropped
		} finally {
			if (current == connection) {
				current = null;
				failPending();
				if (connection.handshaken) {
					listener.onDisconnected();
				}
			}
		}
	}

	private void readLoop(Connection connection, InputStream in) throws IOException {
		ByteArrayOutputStream message = new ByteArrayOutputStream();
		int messageOpcode = -1;
		while (!closed) {
			WebSocketCodec.Frame frame;
			try {
				frame = WebSocketCodec.readFrame(in);
			} catch (SocketTimeoutException timeout) {
				if (System.currentTimeMillis() - connection.lastMessageMs > IDLE_LIMIT_MS) {
					return;
				}
				connection.send("{\"type\":\"ping\"}");
				continue;
			}
			switch (frame.opcode()) {
				case WebSocketCodec.OP_CLOSE -> {
					connection.sendFrame(WebSocketCodec.OP_CLOSE, frame.payload().length >= 2 ? new byte[]{frame.payload()[0], frame.payload()[1]} : new byte[0]);
					return;
				}
				case WebSocketCodec.OP_PING -> connection.sendFrame(WebSocketCodec.OP_PONG, frame.payload());
				case WebSocketCodec.OP_PONG -> connection.lastMessageMs = System.currentTimeMillis();
				case WebSocketCodec.OP_TEXT, WebSocketCodec.OP_BINARY, WebSocketCodec.OP_CONTINUATION -> {
					if (frame.opcode() != WebSocketCodec.OP_CONTINUATION) {
						message.reset();
						messageOpcode = frame.opcode();
					}
					message.write(frame.payload());
					if (message.size() > WebSocketCodec.MAX_MESSAGE) {
						throw new IOException("message too large");
					}
					if (frame.fin() && messageOpcode == WebSocketCodec.OP_TEXT) {
						connection.lastMessageMs = System.currentTimeMillis();
						onText(connection, message.toString(StandardCharsets.UTF_8));
					}
				}
				default -> {
					return;
				}
			}
		}
	}

	private void onText(Connection connection, String text) {
		Object msg = Json.parseOrNull(text);
		String type = Json.str(msg, "type");
		if (type == null) {
			return;
		}
		switch (type) {
			case "hello" -> {
				connection.pluginVersion = Json.str(msg, "version");
				connection.handshaken = true;
				Map<String, Object> welcome = new LinkedHashMap<>();
				welcome.put("type", "welcome");
				welcome.put("mod", "delusional_sync");
				welcome.put("protocol", PROTOCOL);
				connection.send(Json.write(welcome));
				listener.onConnected(connection.pluginVersion);
			}
			case "state" -> {
				if (!connection.handshaken) {
					connection.handshaken = true;
					listener.onConnected(null);
				}
				PlaybackState state = parseState(msg, System.currentTimeMillis());
				if (state != null) {
					listener.onState(state);
				}
			}
			case "lyrics" -> {
				int id = (int) Json.num(msg, "requestId", -1);
				CompletableFuture<Object> future = pending.remove(id);
				if (future != null) {
					future.complete(Json.bool(msg, "ok", false) ? Json.get(msg, "data") : null);
				}
			}
			default -> {
				// ping/pong and unknown messages are ignored
			}
		}
	}

	/** Builds a {@link PlaybackState} from a plugin {@code state} message; a missing track means "nothing playing". */
	public static PlaybackState parseState(Object msg, long nowMs) {
		Object track = Json.get(msg, "track");
		if (Json.obj(track) == null) {
			return new PlaybackState(null, null, null, null, 0, 0, nowMs, false, 1, null, List.of(), "spicetify");
		}
		long sentAt = Math.round(Json.num(msg, "sentAt", nowMs));
		if (Math.abs(sentAt - nowMs) > 5_000) {
			sentAt = nowMs; // clocks disagree (should not happen on one PC) — trust our own clock
		}
		List<TrackInfo> next = new ArrayList<>();
		for (Object n : Json.arr(Json.get(msg, "next"))) {
			TrackInfo info = trackInfo(n);
			if (info != null) {
				next.add(info);
			}
		}
		TrackInfo info = trackInfo(track);
		return new PlaybackState(info.spotifyId(), info.title(), info.artist(), info.album(), info.durationMs(),
				Math.round(Json.num(msg, "positionMs", 0)), sentAt, Json.bool(msg, "playing", false), Json.num(msg, "speed", 1),
				Json.str(track, "cover"), next, "spicetify");
	}

	private static TrackInfo trackInfo(Object track) {
		if (Json.obj(track) == null) {
			return null;
		}
		List<String> artists = new ArrayList<>();
		for (Object a : Json.arr(Json.get(track, "artists"))) {
			if (a != null) {
				artists.add(a.toString());
			}
		}
		String artist = artists.isEmpty() ? Json.str(track, "artist") : String.join(", ", artists);
		return new TrackInfo(Json.str(track, "id"), Json.str(track, "title"), artist, Json.str(track, "album"),
				Math.round(Json.num(track, "durationMs", 0)));
	}

	private void failPending() {
		for (CompletableFuture<Object> f : pending.values()) {
			f.complete(null);
		}
		pending.clear();
	}

	private static Map<String, String> readHttpHeaders(InputStream in) throws IOException {
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		int matched = 0;
		while (buffer.size() < 16_384) {
			int b = in.read();
			if (b < 0) {
				return null;
			}
			buffer.write(b);
			matched = (b == '\r' || b == '\n') ? matched + 1 : 0;
			if (matched == 4) {
				break;
			}
		}
		String[] lines = buffer.toString(StandardCharsets.ISO_8859_1).split("\r\n");
		if (lines.length == 0 || !lines[0].startsWith("GET ")) {
			return null;
		}
		Map<String, String> headers = new LinkedHashMap<>();
		for (int i = 1; i < lines.length; i++) {
			int colon = lines[i].indexOf(':');
			if (colon > 0) {
				headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
			}
		}
		return headers;
	}

	private static void writeHttp(OutputStream out, String status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		String head = "HTTP/1.1 " + status + "\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: " + bytes.length
				+ "\r\nConnection: close\r\n\r\n";
		out.write(head.getBytes(StandardCharsets.US_ASCII));
		out.write(bytes);
		out.flush();
	}

	@Override
	public void close() {
		closed = true;
		Connection c = current;
		if (c != null) {
			c.closeQuietly();
		}
		try {
			if (serverSocket != null) {
				serverSocket.close();
			}
		} catch (IOException ignored) {
			// closing anyway
		}
		failPending();
	}

	private static final class Connection {
		final Socket socket;
		volatile OutputStream out;
		volatile boolean handshaken;
		volatile String pluginVersion;
		volatile long lastMessageMs = System.currentTimeMillis();

		Connection(Socket socket) {
			this.socket = socket;
		}

		boolean send(String text) {
			return sendFrame(WebSocketCodec.OP_TEXT, text.getBytes(StandardCharsets.UTF_8));
		}

		synchronized boolean sendFrame(int opcode, byte[] payload) {
			if (out == null) {
				return false;
			}
			try {
				WebSocketCodec.writeFrame(out, opcode, payload);
				return true;
			} catch (IOException e) {
				closeQuietly();
				return false;
			}
		}

		void closeQuietly() {
			try {
				socket.close();
			} catch (IOException ignored) {
				// already closed
			}
		}
	}
}
