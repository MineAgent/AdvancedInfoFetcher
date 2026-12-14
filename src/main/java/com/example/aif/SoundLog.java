// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.function.LongSupplier;

/**
 * Queue of subtitle-bearing sounds the client starts, consumed by {@code GET /sound}.
 *
 * <p>The mixin records the subtitle text, the direction at playback start and the monotonic start
 * time. Each read reports sounds no older than the requested window (5, 10 or 30 seconds), drops
 * everything else and clears the whole queue. A sound is never retained beyond
 * {@value #MAX_AGE_SECONDS} seconds. Timing is done at read time, so ages are calculated using a
 * single clock value for the response.</p>
 *
 * <p>{@link #drain(int)} omits background sounds (footsteps, music, ambient, UI and weather);
 * {@link #drainAll(int)} returns every sound in the same shared queue. Because every read clears
 * the queue, a read whose requested window reaches back further than the time since the previous
 * read reports that shorter history explicitly.</p>
 */
public final class SoundLog {
	/** The one queue shared by the mixin (producer) and the HTTP handler (consumer). */
	public static final SoundLog INSTANCE = new SoundLog(System::nanoTime);

	/** Sounds strictly older than this are discarded when the queue is read. */
	static final long MAX_AGE_SECONDS = 30;
	private static final long MAX_AGE_NANOS = MAX_AGE_SECONDS * 1_000_000_000L;

	/** Windows callers may request, in seconds. */
	static final int[] WINDOWS = {5, 10, 30};

	private final Deque<Record> records = new ArrayDeque<>();
	private final LongSupplier clock;
	private long dropped;
	private boolean hasRead;
	private long lastReadAtNanos;

	SoundLog(LongSupplier clock) {
		this.clock = clock;
	}

	/** The side of the listener a sound came from, as shown by the vanilla subtitle arrows. */
	public enum Direction {
		LEFT("左"),
		CENTER("中"),
		RIGHT("右");

		private final String label;

		Direction(String label) {
			this.label = label;
		}
	}

	private record Record(String subtitle, Direction direction, boolean background, long startedAtNanos) {
	}

	/**
	 * Appends one started subtitle-bearing sound. Called on the client thread.
	 *
	 * @param subtitle the localized subtitle text exactly as the sound event provides it
	 * @param direction the side of the listener the sound came from when playback started
	 * @param soundId the sound event's namespaced id, used to recognize background sounds
	 */
	public void add(String subtitle, Direction direction, String soundId) {
		if (subtitle == null || subtitle.isEmpty() || direction == null) {
			return;
		}

		String line = oneLine(subtitle);
		boolean background = isBackground(soundId);
		synchronized (this) {
			if (records.size() >= LineBuffer.CAPACITY) {
				records.removeFirst();
				dropped++;
			}
			records.addLast(new Record(line, direction, background, clock.getAsLong()));
		}
	}

	/**
	 * Returns the non-background sounds in the shared queue within the requested window and clears
	 * the whole queue.
	 *
	 * @param windowSeconds 5, 10 or 30
	 * @see #drain(boolean, int)
	 */
	public String drain(int windowSeconds) {
		return drain(false, windowSeconds);
	}

	/**
	 * Returns every subtitle sound in the shared queue within the requested window and clears the
	 * whole queue.
	 *
	 * @param windowSeconds 5, 10 or 30
	 * @see #drain(boolean, int)
	 */
	public String drainAll(int windowSeconds) {
		return drain(true, windowSeconds);
	}

	/**
	 * Drains the whole queue. Ages are calculated from the start time to this read, using one clock
	 * value for the whole response. Background records and records outside the requested window are
	 * removed either way, so the other endpoint cannot return them after this read.
	 *
	 * <p>If the previous read happened less than {@code windowSeconds} ago, the response starts
	 * with a notice that only that much history is available. The first read has no such baseline.
	 * Every read, even one that outputs nothing, becomes the next read's baseline.</p>
	 *
	 * @param includeBackground whether to output background sounds as well as foreground ones
	 * @param windowSeconds only {@code 5}, {@code 10} and {@code 30} are accepted
	 * @return one {@code "<字幕> <左|中|右> <秒数>"} line per output sound, oldest first, plus
	 *         notices for short history, expiry or overflow; an empty string when nothing is output
	 */
	private String drain(boolean includeBackground, int windowSeconds) {
		if (!isAllowedWindow(windowSeconds)) {
			throw new IllegalArgumentException("window must be 5, 10 or 30 seconds");
		}

		long windowNanos = windowSeconds * 1_000_000_000L;
		StringBuilder lines = new StringBuilder(256);
		String shortfall = null;
		long expired = 0;
		long overflowed;

		synchronized (this) {
			long now = clock.getAsLong();

			if (hasRead) {
				long sinceLastRead = Math.max(0L, now - lastReadAtNanos);
				if (sinceLastRead < windowNanos) {
					shortfall = "注意：请求最近 " + windowSeconds + " 秒，但自上次读取只过去 "
							+ floorSeconds(sinceLastRead) + " 秒；更早的记录已被清空\n";
				}
			}

			while (!records.isEmpty()) {
				Record record = records.removeFirst();
				long elapsedNanos = Math.max(0L, now - record.startedAtNanos());
				if (elapsedNanos > MAX_AGE_NANOS) {
					expired++;
					continue;
				}
				if (elapsedNanos > windowNanos) {
					continue;
				}
				if (record.background() && !includeBackground) {
					continue;
				}
				lines.append(record.subtitle()).append(' ')
						.append(record.direction().label).append(' ')
						.append(seconds(elapsedNanos)).append('\n');
			}

			overflowed = dropped;
			dropped = 0;
			lastReadAtNanos = now;
			hasRead = true;
		}

		StringBuilder out = new StringBuilder(lines.length() + 128);
		if (shortfall != null) {
			out.append(shortfall);
		}
		if (expired > 0) {
			out.append("注意：已丢弃 ").append(expired)
					.append(" 条超过 ").append(MAX_AGE_SECONDS).append(" 秒的声音\n");
		}
		if (overflowed > 0) {
			out.append("注意：声音过多，缓冲区已丢弃 ").append(overflowed)
					.append(" 条早期声音\n");
		}
		return out.append(lines).toString();
	}

	/** @return true when {@code windowSeconds} is one of the supported read windows */
	static boolean isAllowedWindow(int windowSeconds) {
		for (int window : WINDOWS) {
			if (window == windowSeconds) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @param soundId a namespaced sound event id, or {@code null}
	 * @return true for footsteps, music, ambient, UI and weather sounds
	 */
	static boolean isBackground(String soundId) {
		if (soundId == null) {
			return false;
		}
		int colon = soundId.indexOf(':');
		String path = colon < 0 ? soundId : soundId.substring(colon + 1);
		return path.endsWith(".step")
				|| path.startsWith("music.")
				|| path.startsWith("music_disc.")
				|| path.startsWith("ambient.")
				|| path.startsWith("ui.")
				|| path.startsWith("weather.");
	}

	/** Keeps a subtitle on one line, escaping embedded breaks as literal {@code \r} / {@code \n}. */
	private static String oneLine(String text) {
		return text.replace("\r", "\\r").replace("\n", "\\n");
	}

	/** @return a fixed 2 decimal rendering of a nanosecond duration in seconds */
	private static String seconds(long nanos) {
		return String.format(Locale.ROOT, "%.2f", nanos / 1_000_000_000.0);
	}

	/** @return seconds truncated (not rounded) to 2 decimals, for the short-history notice */
	private static String floorSeconds(long nanos) {
		long hundredths = nanos / 10_000_000L;
		return String.format(Locale.ROOT, "%d.%02d", hundredths / 100, hundredths % 100);
	}
}
