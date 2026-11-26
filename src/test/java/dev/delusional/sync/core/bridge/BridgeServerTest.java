package dev.delusional.sync.core.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.playback.PlaybackState;

class BridgeServerTest {
	private static final class Recorder implements BridgeServer.Listener {
		final AtomicReference<PlaybackState> state = new AtomicReference<>();
		final CountDownLatch gotState = new CountDownLatch(1);
		final CountDownLatch connected = new CountDownLatch(1);
		final CountDownLatch disconnected = new CountDownLatch(1);

		@Override
		public void onState(PlaybackState s) {
			state.set(s);
			gotState.countDown();
		}

		@Override
		public void onConnected(String version) {
			connected.countDown();
		}

		@Override
		public void onDisconnected() {
			disconnected.countDown();
		}
	}

	private static final class Client implements WebSocket.Listener {
		final LinkedBlockingQueue<String> inbox = new LinkedBlockingQueue<>();
		private final StringBuilder partial = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			partial.append(data);
			if (last) {
				inbox.add(partial.toString());
				partial.setLength(0);
			}
			ws.request(1);
			return null;
		}
	}

	private static int freePort() throws Exception {
		try (java.net.ServerSocket s = new java.net.ServerSocket(0)) {
			return s.getLocalPort();
		}
	}

	@Test
	void stateMessagesReachTheListenerAndLyricsRequestsRoundTrip() throws Exception {
		int port = freePort();
		Recorder recorder = new Recorder();
		try (BridgeServer server = new BridgeServer(port, recorder, msg -> { })) {
			server.start();
			Client client = new Client();
			WebSocket ws = HttpClient.newHttpClient().newWebSocketBuilder()
					.header("Origin", "https://xpui.app.spotify.com")
					.buildAsync(URI.create("ws://127.0.0.1:" + port + "/"), client).get(5, TimeUnit.SECONDS);
			ws.sendText("{\"type\":\"hello\",\"plugin\":\"delusional_sync_searcher\",\"version\":\"1.0.0\"}", true).get();
			assertTrue(recorder.connected.await(5, TimeUnit.SECONDS));
			String welcome = client.inbox.poll(5, TimeUnit.SECONDS);
			assertEquals("welcome", Json.str(Json.parse(welcome), "type"));

			long now = System.currentTimeMillis();
			ws.sendText("{\"type\":\"state\",\"sentAt\":" + now + ",\"positionMs\":12345,\"playing\":true,\"speed\":1,"
					+ "\"track\":{\"id\":\"4uLU6hMCjMI75M1A2tKUQC\",\"title\":\"Песня\",\"artists\":[\"A\",\"B\"],\"album\":\"Al\",\"durationMs\":200000,\"cover\":\"https://i.scdn.co/image/x\"},"
					+ "\"next\":[{\"id\":\"0VjIjW4GlUZAMYd2vXMi3b\",\"title\":\"Next\",\"artists\":[\"C\"],\"album\":\"N\",\"durationMs\":100000}]}", true).get();
			assertTrue(recorder.gotState.await(5, TimeUnit.SECONDS));
			PlaybackState s = recorder.state.get();
			assertEquals("4uLU6hMCjMI75M1A2tKUQC", s.trackId());
			assertEquals("A, B", s.artist());
			assertEquals(12345, s.positionMs());
			assertEquals(1, s.next().size());
			assertTrue(s.playing());

			CompletableFuture<Object> lyrics = server.requestSpotifyLyrics("4uLU6hMCjMI75M1A2tKUQC");
			assertNotNull(lyrics);
			String request = client.inbox.poll(5, TimeUnit.SECONDS);
			Object req = Json.parse(request);
			assertEquals("getSpotifyLyrics", Json.str(req, "type"));
			ws.sendText("{\"type\":\"lyrics\",\"requestId\":" + Json.str(req, "requestId") + ",\"ok\":true,\"data\":{\"lyrics\":{\"syncType\":\"LINE_SYNCED\",\"lines\":[]}}}", true).get();
			Object data = lyrics.get(5, TimeUnit.SECONDS);
			assertEquals("LINE_SYNCED", Json.str(Json.get(data, "lyrics"), "syncType"));

			ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye").get();
			assertTrue(recorder.disconnected.await(5, TimeUnit.SECONDS));
		}
	}

	@Test
	void foreignOriginIsRejected() throws Exception {
		int port = freePort();
		try (BridgeServer server = new BridgeServer(port, new Recorder(), msg -> { })) {
			server.start();
			CompletableFuture<WebSocket> f = HttpClient.newHttpClient().newWebSocketBuilder()
					.header("Origin", "https://evil.example")
					.buildAsync(URI.create("ws://127.0.0.1:" + port + "/"), new Client());
			boolean failed;
			try {
				f.get(5, TimeUnit.SECONDS);
				failed = false;
			} catch (Exception e) {
				failed = true;
			}
			assertTrue(failed, "handshake from a random website must fail");
		}
	}
}
