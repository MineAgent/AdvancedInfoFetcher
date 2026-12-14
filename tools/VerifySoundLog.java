// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import java.util.Locale;

/**
 * Standalone checks for {@link SoundLog}, using a controlled clock instead of launching Minecraft.
 *
 * <pre>
 * javac --release 25 -encoding UTF-8 -d /tmp/aif-sound-verify \
 *   src/main/java/com/example/aif/SoundLog.java src/main/java/com/example/aif/LineBuffer.java \
 *   tools/VerifySoundLog.java
 * java -cp /tmp/aif-sound-verify com.example.aif.VerifySoundLog
 * </pre>
 */
public final class VerifySoundLog {
	private static final long SECOND = 1_000_000_000L;
	private static final String FOREGROUND = "minecraft:block.stone.break";
	private static long now;

	private VerifySoundLog() {
	}

	public static void main(String[] args) {
		agesAreComputedAtReadTimeAndDrainClears();
		windowsSelectWhichAgesAreOutput();
		staleRecordsAreDroppedOnRead();
		shortHistoryIsReported();
		backgroundSoundsAreHiddenByDefault();
		directionsAndSubtitleTextArePreserved();
		overflowDropsOldestAndReportsCount();
		invalidEntriesAreIgnored();
		unsupportedWindowsAreRejected();
		System.out.println("VerifySoundLog: all checks passed");
	}

	private static SoundLog log() {
		return new SoundLog(() -> now);
	}

	private static void agesAreComputedAtReadTimeAndDrainClears() {
		now = SECOND;
		SoundLog log = log();
		log.add("方块：被破坏", SoundLog.Direction.LEFT, FOREGROUND);

		now = 2 * SECOND + 250_000_000L;
		log.add("末影人：传送", SoundLog.Direction.RIGHT, FOREGROUND);

		now = 4 * SECOND + 500_000_000L;
		expect(log.drain(5), "方块：被破坏 左 3.50\n末影人：传送 右 2.25\n", "read-time ages");
		now = 10 * SECOND;
		expect(log.drain(5), "", "drain clears the queue");
	}

	private static void windowsSelectWhichAgesAreOutput() {
		expect(readWithWindow(5), "五秒前 中 5.00\n", "5 seconds includes the boundary");
		expect(readWithWindow(10), "九秒前 中 9.00\n五秒前 中 5.00\n", "10 seconds");
		expect(readWithWindow(30),
				"二十一秒前 中 21.00\n九秒前 中 9.00\n五秒前 中 5.00\n", "30 seconds");
	}

	private static String readWithWindow(int windowSeconds) {
		now = 0;
		SoundLog log = log();
		log.add("二十一秒前", SoundLog.Direction.CENTER, FOREGROUND);
		now = 12 * SECOND;
		log.add("九秒前", SoundLog.Direction.CENTER, FOREGROUND);
		now = 16 * SECOND;
		log.add("五秒前", SoundLog.Direction.CENTER, FOREGROUND);
		now = 21 * SECOND;
		return log.drain(windowSeconds);
	}

	private static void staleRecordsAreDroppedOnRead() {
		now = 0;
		SoundLog log = log();
		log.add("刚听到的", SoundLog.Direction.CENTER, FOREGROUND);

		now = 30 * SECOND;
		log.add("到边界", SoundLog.Direction.LEFT, FOREGROUND);
		now = 60 * SECOND;
		expect(log.drain(30),
				"注意：已丢弃 1 条超过 30 秒的声音\n到边界 左 30.00\n",
				"exactly 30 seconds is kept, older is dropped");

		now = 0;
		SoundLog stale = log();
		stale.add("过期", SoundLog.Direction.RIGHT, FOREGROUND);
		now = 30 * SECOND + 10_000_000L;
		expect(stale.drain(30), "注意：已丢弃 1 条超过 30 秒的声音\n", "drop after 30 seconds");
		now += 31 * SECOND;
		expect(stale.drain(30), "", "expiry notice is not repeated");
	}

	private static void shortHistoryIsReported() {
		now = 0;
		SoundLog empty = log();
		expect(empty.drain(30), "", "first read has no history baseline");
		now = 10 * SECOND;
		expect(empty.drain(30),
				"注意：请求最近 30 秒，但自上次读取只过去 10.00 秒；更早的记录已被清空\n",
				"an empty read still becomes the next baseline");

		now = 0;
		SoundLog largeWindow = log();
		expect(largeWindow.drain(5), "", "clear large-window baseline");
		now = 10 * SECOND;
		largeWindow.add("方块：被破坏", SoundLog.Direction.LEFT, FOREGROUND);
		expect(largeWindow.drain(30),
				"注意：请求最近 30 秒，但自上次读取只过去 10.00 秒；更早的记录已被清空\n"
						+ "方块：被破坏 左 0.00\n",
				"requesting more history after a recent read");

		now = 0;
		SoundLog defaultWindow = log();
		expect(defaultWindow.drain(5), "", "clear default-window baseline");
		now = 2 * SECOND;
		defaultWindow.add("方块：被破坏", SoundLog.Direction.LEFT, FOREGROUND);
		expect(defaultWindow.drain(5),
				"注意：请求最近 5 秒，但自上次读取只过去 2.00 秒；更早的记录已被清空\n"
						+ "方块：被破坏 左 0.00\n",
				"the default 5 second window is checked too");

		now = 0;
		SoundLog enough = log();
		expect(enough.drain(10), "", "clear full-window baseline");
		now = 10 * SECOND;
		expect(enough.drain(10), "", "an exact full window is available");

		now = 0;
		SoundLog truncated = log();
		expect(truncated.drain(10), "", "clear truncation baseline");
		now = 9 * SECOND + 999_000_000L;
		expect(truncated.drain(10),
				"注意：请求最近 10 秒，但自上次读取只过去 9.99 秒；更早的记录已被清空\n",
				"short-history seconds are truncated, not rounded");
	}

	private static void backgroundSoundsAreHiddenByDefault() {
		now = 0;
		SoundLog filtered = log();
		filtered.add("方块：被破坏", SoundLog.Direction.LEFT, FOREGROUND);
		filtered.add("脚步声", SoundLog.Direction.CENTER, "minecraft:entity.player.step");
		filtered.add("洞穴声", SoundLog.Direction.CENTER, "minecraft:ambient.cave");
		filtered.add("音乐", SoundLog.Direction.CENTER, "minecraft:music.overworld.jungle");
		expect(filtered.drain(5), "方块：被破坏 左 0.00\n", "default omits background sounds");
		now = 5 * SECOND;
		expect(filtered.drainAll(5), "", "default read clears the shared queue");

		now = 0;
		SoundLog all = log();
		all.add("脚步声", SoundLog.Direction.LEFT, "minecraft:entity.player.step");
		all.add("方块：被破坏", SoundLog.Direction.RIGHT, FOREGROUND);
		all.add("音乐", SoundLog.Direction.CENTER, "minecraft:music.overworld.jungle");
		all.add("唱片", SoundLog.Direction.CENTER, "minecraft:music_disc.cat");
		all.add("雨声", SoundLog.Direction.CENTER, "minecraft:weather.rain");
		all.add("按钮", SoundLog.Direction.CENTER, "minecraft:ui.button.click");
		all.add("洞穴声", SoundLog.Direction.CENTER, "minecraft:ambient.cave");
		expect(all.drainAll(5),
				"脚步声 左 0.00\n方块：被破坏 右 0.00\n音乐 中 0.00\n唱片 中 0.00\n"
						+ "雨声 中 0.00\n按钮 中 0.00\n洞穴声 中 0.00\n",
				"all endpoint includes background sounds");
	}

	private static void directionsAndSubtitleTextArePreserved() {
		now = 0;
		SoundLog log = log();
		log.add("a b", SoundLog.Direction.CENTER, FOREGROUND);
		log.add("左\n右\r", SoundLog.Direction.LEFT, FOREGROUND);
		log.add("右", SoundLog.Direction.RIGHT, FOREGROUND);

		expect(log.drain(5), "a b 中 0.00\n左\\n右\\r 左 0.00\n右 右 0.00\n",
				"direction labels, spaces and escaped line breaks");
	}

	private static void overflowDropsOldestAndReportsCount() {
		now = 0;
		SoundLog log = log();
		for (int i = 0; i < LineBuffer.CAPACITY + 2; i++) {
			log.add("s" + i, SoundLog.Direction.CENTER, FOREGROUND);
		}

		String[] lines = log.drain(5).split("\n", -1);
		expect(lines[0], "注意：声音过多，缓冲区已丢弃 2 条早期声音", "overflow notice");
		expect(lines[1], "s2 中 0.00", "oldest entries dropped");
		if (lines.length != LineBuffer.CAPACITY + 2) {
			throw new AssertionError("unexpected line count: " + lines.length);
		}
		now = 5 * SECOND;
		expect(log.drain(5), "", "overflow notice is not repeated");

		now = 0;
		SoundLog combined = log();
		expect(combined.drain(30), "", "clear combined-notice baseline");
		now = SECOND;
		for (int i = 0; i < LineBuffer.CAPACITY + 1; i++) {
			combined.add("c" + i, SoundLog.Direction.CENTER, FOREGROUND);
		}
		String[] both = combined.drain(30).split("\n", -1);
		expect(both[0],
				"注意：请求最近 30 秒，但自上次读取只过去 1.00 秒；更早的记录已被清空",
				"short history notice comes first");
		expect(both[1], "注意：声音过多，缓冲区已丢弃 1 条早期声音", "overflow comes second");
		expect(both[2], "c1 中 0.00", "records come last");
	}

	private static void invalidEntriesAreIgnored() {
		now = 0;
		SoundLog log = log();
		log.add(null, SoundLog.Direction.LEFT, FOREGROUND);
		log.add("", SoundLog.Direction.LEFT, FOREGROUND);
		log.add("x", null, FOREGROUND);
		expect(log.drain(5), "", "null/empty entries");
	}

	private static void unsupportedWindowsAreRejected() {
		now = 0;
		SoundLog log = log();
		try {
			log.drain(15);
			throw new AssertionError("unsupported window was accepted");
		} catch (IllegalArgumentException expected) {
			// expected
		}
		try {
			log.drainAll(60);
			throw new AssertionError("unsupported all-sounds window was accepted");
		} catch (IllegalArgumentException expected) {
			// expected
		}
	}

	private static void expect(String actual, String expected, String what) {
		if (!actual.equals(expected)) {
			throw new AssertionError(String.format(Locale.ROOT,
					"%s%n--- expected ---%n%s--- actual ---%n%s", what, expected, actual));
		}
	}
}
