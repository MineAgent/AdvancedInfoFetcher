// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import com.example.httpd.HttpdProvider;
import com.example.httpd.PathHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The read-only info endpoints, mounted under the shared server's {@code /aif} prefix.
 *
 * <ul>
 *   <li>{@code GET /aif/} returns the manual.</li>
 *   <li>{@code GET /aif/info} returns position/facing/vitals/effects and the targeted block.</li>
 *   <li>{@code GET /aif/inventory} returns the carried items as plain text.</li>
 *   <li>{@code GET /aif/msg} returns the chat lines that arrived since the previous call.</li>
 *   <li>{@code GET /aif/sound} returns non-background subtitle sounds from a 5, 10 or 30 second
 *       window; 5 seconds is the default.</li>
 *   <li>{@code GET /aif/allsound} returns all subtitle sounds from the same selectable windows.</li>
 *   <li>{@code GET /aif/world} returns dimension, time and weather.</li>
 *   <li>{@code GET /aif/block?x=...&y=...&z=...} returns the block state and light at one
 *       position in the current dimension.</li>
 * </ul>
 *
 * <p>The HTTP server itself (127.0.0.1:3420) belongs to MGHttpdProvider; this class only serves
 * the paths it is handed below the prefix, so {@code /info} here means {@code /aif/info}.</p>
 */
public final class InfoEndpoint implements PathHandler {
	public static final String PREFIX = "/aif";
	public static final String NAME = "AdvancedInfoFetcher — 只读状态 (玩家/坐标方块/背包/聊天/声音/世界)";
	private static final String BLOCK_USAGE =
			"usage: GET /aif/block?x=<int>&y=<int>&z=<int> (block coordinates, no decimals or ~)\n";

	/** What the provider's {@code GET /} index lists for this mod. */
	public static final List<HttpdProvider.Endpoint> ENDPOINTS = List.of(
			new HttpdProvider.Endpoint("GET", "/aif/", "使用说明"),
			new HttpdProvider.Endpoint("GET", "/aif/info", "玩家状态与目标方块/光照 (别名 /aif/player)"),
			new HttpdProvider.Endpoint("GET", "/aif/block", "按坐标查询方块 (x/y/z 参数; 别名 /aif/block.txt)"),
			new HttpdProvider.Endpoint("GET", "/aif/inventory", "背包与容器 (别名 /aif/inv)"),
			new HttpdProvider.Endpoint("GET", "/aif/world", "维度/时间/天气 (别名 /aif/dimension)"),
			new HttpdProvider.Endpoint("GET", "/aif/msg", "上次读取后的聊天 (别名 /aif/chat)"),
			new HttpdProvider.Endpoint("GET", "/aif/sound", "字幕声音, 默认最近5秒, 不含背景声 (别名 /aif/sounds; 窗口 /aif/sound/{5s,10s,30s})"),
			new HttpdProvider.Endpoint("GET", "/aif/allsound", "全部字幕声音, 默认最近5秒 (别名 /aif/sound/all; 窗口 /aif/allsound/{5s,10s,30s})"));

	private static final Logger LOG = LogManager.getLogger("aif");

	private final InfoProvider provider;

	public InfoEndpoint(InfoProvider provider) {
		this.provider = provider;
	}

	@Override
	public void handle(HttpExchange exchange, String path) throws IOException {
		try {
			String method = exchange.getRequestMethod();
			if (!"GET".equals(method) && !"HEAD".equals(method)) {
				exchange.getResponseHeaders().set("Allow", "GET, HEAD");
				respond(exchange, 405, "method not allowed: " + method + " (use GET)\n");
				return;
			}

			if (isRetiredKeySoundPath(path)) {
				respond(exchange, 404, "接口已移除：请改用 GET /aif/sound\n");
				return;
			}
			if (isInfoPath(path)) {
				handleInfo(exchange);
				return;
			}
			if (isInventoryPath(path)) {
				handleInventory(exchange);
				return;
			}
			if (isMessagePath(path)) {
				handleMessages(exchange);
				return;
			}
			int allWindow = requestedWindow(path, "/allsound");
			if (allWindow < 0) {
				respondInvalidWindow(exchange);
				return;
			}
			if (allWindow > 0) {
				handleAllSounds(exchange, allWindow);
				return;
			}
			if (isAllSoundPath(path)) {
				handleAllSounds(exchange, 5);
				return;
			}
			int soundWindow = requestedWindow(path, "/sound");
			if (soundWindow < 0) {
				respondInvalidWindow(exchange);
				return;
			}
			if (soundWindow > 0) {
				handleSounds(exchange, soundWindow);
				return;
			}
			if (isSoundPath(path)) {
				handleSounds(exchange, 5);
				return;
			}
			if (isWorldPath(path)) {
				handleWorld(exchange);
				return;
			}
			if (isBlockPath(path)) {
				handleBlock(exchange);
				return;
			}
			respond(exchange, 200, Help.text());
		} catch (Exception e) {
			LOG.warn("request failed", e);
			respond(exchange, 500, "internal error: " + e + "\n");
		}
		// the provider closes the exchange
	}

	private static boolean isInfoPath(String path) {
		return "/info".equals(path) || "/info.txt".equals(path) || "/player".equals(path);
	}

	private static boolean isInventoryPath(String path) {
		return "/inventory".equals(path) || "/inventory.txt".equals(path) || "/inv".equals(path);
	}

	private static boolean isMessagePath(String path) {
		return "/msg".equals(path) || "/msg.txt".equals(path) || "/chat".equals(path);
	}

	private static boolean isSoundPath(String path) {
		return "/sound".equals(path) || "/sound.txt".equals(path) || "/sounds".equals(path);
	}

	private static boolean isAllSoundPath(String path) {
		return "/allsound".equals(path) || "/allsound.txt".equals(path)
				|| "/allsounds".equals(path) || "/sound/all".equals(path)
				|| "/soundall".equals(path);
	}

	/** Paths of the removed important-sound endpoint; they answer 404 instead of the manual. */
	private static boolean isRetiredKeySoundPath(String path) {
		return "/keysnd".equals(path) || "/keysnd.txt".equals(path) || "/keysounds".equals(path);
	}

	/**
	 * Decodes the numeric window in {@code <prefix>/<seconds>s}; returns 0 when the path does not
	 * have that shape and -1 when it is numeric but not one of the supported windows.
	 */
	private static int requestedWindow(String path, String prefix) {
		String start = prefix + "/";
		if (!path.startsWith(start) || !path.endsWith("s")) {
			return 0;
		}
		String digits = path.substring(start.length(), path.length() - 1);
		if (digits.isEmpty()) {
			return 0;
		}
		for (int i = 0; i < digits.length(); i++) {
			if (!Character.isDigit(digits.charAt(i))) {
				return 0;
			}
		}
		try {
			int window = Integer.parseInt(digits);
			return SoundLog.isAllowedWindow(window) ? window : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static void respondInvalidWindow(HttpExchange exchange) throws IOException {
		respond(exchange, 400, "invalid sound window: use 5s, 10s or 30s\n");
	}

	private static boolean isWorldPath(String path) {
		return "/world".equals(path) || "/world.txt".equals(path) || "/dimension".equals(path);
	}

	private static boolean isBlockPath(String path) {
		return "/block".equals(path) || "/block.txt".equals(path);
	}

	private void handleInfo(HttpExchange exchange) throws IOException {
		respondSnapshot(exchange, "player info", provider::info);
	}

	private void handleInventory(HttpExchange exchange) throws IOException {
		respondSnapshot(exchange, "inventory", provider::inventory);
	}

	private void handleWorld(HttpExchange exchange) throws IOException {
		respondSnapshot(exchange, "world", provider::world);
	}

	private void handleBlock(HttpExchange exchange) throws IOException {
		int[] coordinates;
		try {
			coordinates = parseBlockCoordinates(exchange.getRequestURI().getRawQuery());
		} catch (IllegalArgumentException e) {
			respond(exchange, 400, "invalid block query: " + e.getMessage() + "\n" + BLOCK_USAGE);
			return;
		}

		if (!provider.isReady()) {
			respond(exchange, 409, "game not ready: " + provider.unavailableReason() + "\n");
			return;
		}

		BlockLookup lookup;
		try {
			lookup = provider.blockAt(coordinates[0], coordinates[1], coordinates[2]);
		} catch (RuntimeException e) {
			LOG.warn("block lookup failed", e);
			respond(exchange, 500, "block lookup failed: " + e + "\n");
			return;
		}

		if (lookup == null) {
			respond(exchange, 500, "block lookup failed: no result\n");
			return;
		}
		switch (lookup.status()) {
			case FOUND -> respond(exchange, 200, lookup.body());
			case NO_WORLD -> respond(exchange, 409, "no world loaded (still on a menu?)\n");
			case OUT_OF_BOUNDS -> respond(exchange, 400,
					"block position " + coordinates[0] + " " + coordinates[1] + " " + coordinates[2]
							+ " is outside this dimension's build height\n");
			case CHUNK_NOT_LOADED -> respond(exchange, 409,
					"block is not available: its chunk is not loaded on this client\n");
			case FAILED -> respond(exchange, 500, "block lookup failed\n");
		}
	}

	/**
	 * Parses exactly the three integer parameters {@code x}, {@code y} and {@code z}; everything
	 * else is rejected so typos do not silently fall back to a default position.
	 */
	private static int[] parseBlockCoordinates(String rawQuery) {
		if (rawQuery == null || rawQuery.isEmpty()) {
			throw new IllegalArgumentException("missing x, y and z");
		}

		Map<String, String> values = new HashMap<>();
		for (String pair : rawQuery.split("&", -1)) {
			if (pair.isEmpty()) {
				throw new IllegalArgumentException("empty query parameter");
			}
			int separator = pair.indexOf('=');
			if (separator < 0) {
				throw new IllegalArgumentException("query parameter has no value: " + pair);
			}
			String name = URLDecoder.decode(pair.substring(0, separator), StandardCharsets.UTF_8);
			String value = URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8);
			if (!"x".equals(name) && !"y".equals(name) && !"z".equals(name)) {
				throw new IllegalArgumentException("unknown parameter '" + name + "'");
			}
			if (values.putIfAbsent(name, value) != null) {
				throw new IllegalArgumentException("duplicate parameter '" + name + "'");
			}
		}

		return new int[] {
				parseCoordinate(values, "x"),
				parseCoordinate(values, "y"),
				parseCoordinate(values, "z")
		};
	}

	private static int parseCoordinate(Map<String, String> values, String name) {
		String value = values.get(name);
		if (value == null) {
			throw new IllegalArgumentException("missing parameter '" + name + "'");
		}

		int start = value.startsWith("-") ? 1 : 0;
		if (start == value.length()) {
			throw new IllegalArgumentException("parameter '" + name + "' is not an integer");
		}
		for (int i = start; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c < '0' || c > '9') {
				throw new IllegalArgumentException("parameter '" + name + "' is not an integer");
			}
		}
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("parameter '" + name + "' is outside the int range");
		}
	}

	private void handleMessages(HttpExchange exchange) throws IOException {
		handleDrain(exchange, "chat messages", provider::messages);
	}

	private void handleSounds(HttpExchange exchange, int windowSeconds) throws IOException {
		handleDrain(exchange, "sound events", () -> provider.sounds(windowSeconds));
	}

	private void handleAllSounds(HttpExchange exchange, int windowSeconds) throws IOException {
		handleDrain(exchange, "all sound events", () -> provider.allSounds(windowSeconds));
	}

	/**
	 * Reads and drains one of the since-last-time backlogs ({@code /msg}, {@code /sound},
	 * {@code /allsound}). A {@code HEAD} is rejected instead of honoured: it would consume the
	 * backlog (the drain happens while building the body) and then throw the body away.
	 */
	private void handleDrain(HttpExchange exchange, String what, Supplier<String> snapshot)
			throws IOException {
		if ("HEAD".equals(exchange.getRequestMethod())) {
			exchange.getResponseHeaders().set("Allow", "GET");
			respond(exchange, 405, "method not allowed: HEAD would consume the " + what + " (use GET)\n");
			return;
		}
		respondSnapshot(exchange, what, snapshot);
	}

	/**
	 * Runs {@code snapshot} and writes it, mapping the usual failure modes onto status codes.
	 *
	 * @param what label used in the 500 body
	 */
	private void respondSnapshot(HttpExchange exchange, String what, Supplier<String> snapshot)
			throws IOException {
		if (!provider.isReady()) {
			respond(exchange, 409, "game not ready: " + provider.unavailableReason() + "\n");
			return;
		}

		String body;
		try {
			body = snapshot.get();
		} catch (RuntimeException e) {
			LOG.warn(what + " failed", e);
			respond(exchange, 500, what + " failed: " + e + "\n");
			return;
		}

		if (body == null) {
			respond(exchange, 409, "no world loaded (still on a menu?)\n");
			return;
		}
		respond(exchange, 200, body);
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
		exchange.getResponseHeaders().set("Cache-Control", "no-store");
		if ("HEAD".equals(exchange.getRequestMethod()) || bytes.length == 0) {
			exchange.sendResponseHeaders(status, -1);
			return;
		}
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}
}
