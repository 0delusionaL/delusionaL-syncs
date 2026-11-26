// NAME: delusional_sync_searcher
// AUTHOR: 0delusionaL
// VERSION: 1.0.0
// DESCRIPTION: Streams the current Spotify track, playback position, next track and Spotify's own lyrics
//              to the Minecraft mod "Delusional Sync" over a local WebSocket (ws://127.0.0.1:24850).

/// <reference path="../globals.d.ts" />

(function delusionalSyncSearcher() {
	"use strict";

	const VERSION = "1.0.0";
	const DEFAULT_PORT = 24850;
	const PORT_KEY = "delusional_sync_searcher:port";
	const HEARTBEAT_PLAYING_MS = 1000;
	const HEARTBEAT_PAUSED_MS = 5000;
	const SEEK_JUMP_MS = 1500;

	if (
		typeof window === "undefined" ||
		!window.Spicetify ||
		!Spicetify.Player ||
		!Spicetify.CosmosAsync ||
		typeof Spicetify.Player.getProgress !== "function"
	) {
		setTimeout(delusionalSyncSearcher, 300);
		return;
	}

	let socket = null;
	let retryDelay = 1000;
	let reconnectTimer = null;
	let heartbeatTimer = null;
	let welcomed = false;
	let notifiedThisSession = false;
	let lastSentAt = 0;
	let lastSentPosition = 0;
	let lastSentPlaying = false;
	let lastTrackUri = null;

	// ------------------------------------------------------------------ helpers

	function port() {
		const value = parseInt(localStorage.getItem(PORT_KEY) || "", 10);
		return value > 1023 && value < 65536 ? value : DEFAULT_PORT;
	}

	function imageUrl(url) {
		if (!url || typeof url !== "string") return null;
		if (url.startsWith("spotify:image:")) return "https://i.scdn.co/image/" + url.slice("spotify:image:".length);
		if (url.startsWith("https://")) return url;
		return null;
	}

	function trackId(uri) {
		if (!uri || typeof uri !== "string" || !uri.startsWith("spotify:track:")) return null;
		return uri.split(":")[2] || null;
	}

	function fromPlayerTrack(item) {
		if (!item) return null;
		const id = trackId(item.uri);
		if (!id) return null;
		const md = item.metadata || {};
		let artists = Array.isArray(item.artists) ? item.artists.map((a) => a && a.name).filter(Boolean) : [];
		if (!artists.length && md.artist_name) artists = [md.artist_name];
		const images = (item.album && item.album.images) || item.images || [];
		const small = images.find((i) => i && (i.label === "small" || i.label === "standard"));
		const cover =
			imageUrl(small && small.url) ||
			imageUrl(md.image_small_url) ||
			imageUrl(md.image_url) ||
			imageUrl(images[0] && images[0].url);
		const duration =
			(item.duration && item.duration.milliseconds) || Number(md.duration) || Spicetify.Player.getDuration() || 0;
		return {
			id,
			uri: item.uri,
			title: item.name || md.title || "",
			artists,
			album: (item.album && item.album.name) || md.album_title || "",
			durationMs: duration,
			cover,
		};
	}

	function fromContextTrack(track) {
		const ct = track && (track.contextTrack || track);
		if (!ct) return null;
		const id = trackId(ct.uri);
		if (!id) return null;
		const md = ct.metadata || {};
		const artists = [md.artist_name, md["artist_name:1"], md["artist_name:2"]].filter(Boolean);
		return {
			id,
			uri: ct.uri,
			title: md.title || "",
			artists,
			album: md.album_title || "",
			durationMs: Number(md.duration) || 0,
			cover: imageUrl(md.image_small_url) || imageUrl(md.image_url),
		};
	}

	function nextTracks(data) {
		const out = [];
		const queue = (Spicetify.Queue && Spicetify.Queue.nextTracks) || [];
		for (const entry of queue) {
			const info = fromContextTrack(entry);
			if (info) out.push(info);
			if (out.length >= 2) return out;
		}
		const items = (data && data.nextItems) || [];
		for (const item of items) {
			const info = fromPlayerTrack(item) || fromContextTrack(item);
			if (info) out.push(info);
			if (out.length >= 2) break;
		}
		return out;
	}

	function buildState() {
		const data = Spicetify.Player.data;
		const track = data ? fromPlayerTrack(data.item) : null;
		const playing = !!(data && !data.isPaused && !data.isBuffering);
		return {
			type: "state",
			sentAt: Date.now(),
			positionMs: Math.max(0, Math.round(Spicetify.Player.getProgress() || 0)),
			playing,
			speed: (data && data.speed) || 1,
			track,
			next: track ? nextTracks(data) : [],
		};
	}

	function send(message) {
		if (!socket || socket.readyState !== 1) return false;
		try {
			socket.send(JSON.stringify(message));
			return true;
		} catch (e) {
			return false;
		}
	}

	function sendState() {
		const state = buildState();
		if (send(state)) {
			lastSentAt = state.sentAt;
			lastSentPosition = state.positionMs;
			lastSentPlaying = state.playing;
			lastTrackUri = state.track ? state.track.uri : null;
		}
	}

	// ------------------------------------------------------------------ mod requests

	async function fetchSpotifyLyrics(id) {
		const url =
			"https://spclient.wg.spotify.com/color-lyrics/v2/track/" +
			encodeURIComponent(id) +
			"?format=json&vocalRemoval=false&market=from_token";
		return Spicetify.CosmosAsync.get(url);
	}

	async function handleMessage(raw) {
		let msg;
		try {
			msg = JSON.parse(raw);
		} catch (e) {
			return;
		}
		if (!msg || typeof msg.type !== "string") return;
		switch (msg.type) {
			case "welcome":
				welcomed = true;
				if (!notifiedThisSession && Spicetify.showNotification) {
					notifiedThisSession = true;
					Spicetify.showNotification("Delusional Sync: подключено к Minecraft");
				}
				sendState();
				break;
			case "ping":
				send({ type: "pong" });
				break;
			case "getSpotifyLyrics": {
				const requestId = msg.requestId;
				try {
					const body = await fetchSpotifyLyrics(String(msg.trackId || ""));
					send({ type: "lyrics", requestId, ok: !!(body && body.lyrics), data: body || null });
				} catch (e) {
					send({ type: "lyrics", requestId, ok: false, error: String((e && e.message) || e) });
				}
				break;
			}
			default:
				break;
		}
	}

	// ------------------------------------------------------------------ connection

	function scheduleReconnect() {
		if (reconnectTimer) return;
		reconnectTimer = setTimeout(() => {
			reconnectTimer = null;
			connect();
		}, retryDelay);
		retryDelay = Math.min(retryDelay * 2, 15000);
	}

	function connect() {
		if (socket && (socket.readyState === 0 || socket.readyState === 1)) return;
		let ws;
		try {
			ws = new WebSocket("ws://127.0.0.1:" + port());
		} catch (e) {
			scheduleReconnect();
			return;
		}
		socket = ws;
		ws.onopen = () => {
			retryDelay = 1000;
			welcomed = false;
			send({ type: "hello", plugin: "delusional_sync_searcher", version: VERSION, protocol: 1 });
		};
		ws.onmessage = (event) => handleMessage(event.data);
		ws.onclose = () => {
			if (socket === ws) socket = null;
			welcomed = false;
			scheduleReconnect();
		};
		ws.onerror = () => {
			// onclose follows and schedules the reconnect
		};
	}

	function heartbeat() {
		const now = Date.now();
		const data = Spicetify.Player.data;
		const playing = !!(data && !data.isPaused);
		const interval = playing ? HEARTBEAT_PLAYING_MS : HEARTBEAT_PAUSED_MS;
		if (welcomed && now - lastSentAt >= interval) {
			sendState();
		}
	}

	function onProgress() {
		if (!welcomed) return;
		const now = Date.now();
		const position = Spicetify.Player.getProgress() || 0;
		const expected = lastSentPlaying ? lastSentPosition + (now - lastSentAt) : lastSentPosition;
		if (Math.abs(position - expected) > SEEK_JUMP_MS) {
			sendState(); // the user seeked
		}
	}

	Spicetify.Player.addEventListener("songchange", () => welcomed && sendState());
	Spicetify.Player.addEventListener("onplaypause", () => welcomed && sendState());
	Spicetify.Player.addEventListener("onprogress", onProgress);
	heartbeatTimer = setInterval(heartbeat, 250);

	if (Spicetify.Menu && typeof Spicetify.Menu.Item === "function") {
		try {
			new Spicetify.Menu.Item("Delusional Sync: порт моста", false, () => {
				const value = window.prompt("Порт моста Delusional Sync (как в настройках мода):", String(port()));
				if (value === null) return;
				const parsed = parseInt(value, 10);
				if (parsed > 1023 && parsed < 65536) {
					localStorage.setItem(PORT_KEY, String(parsed));
					if (socket) socket.close();
					retryDelay = 1000;
					connect();
				}
			}).register();
		} catch (e) {
			// menu API differs between Spicetify versions — the port can still be set in localStorage
		}
	}

	connect();
})();
