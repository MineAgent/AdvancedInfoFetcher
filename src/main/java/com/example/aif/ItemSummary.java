// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

/** Minecraft-independent item grouping key and text formatter. */
record ItemSummary(String id, int maximum, int remaining) implements Comparable<ItemSummary> {
	static ItemSummary fromDamage(String id, int maximum, int damage) {
		int max = Math.max(0, maximum);
		int remaining = (int) Math.clamp((long) max - damage, 0L, (long) max);
		return new ItemSummary(id, max, remaining);
	}

	String line(int count) {
		return id + " " + count + (maximum > 0 ? " 耐久：" + remaining + "/" + maximum : "") + "\n";
	}

	@Override
	public int compareTo(ItemSummary other) {
		int order = id.compareTo(other.id);
		if (order == 0) order = Integer.compare(maximum, other.maximum);
		if (order == 0) order = Integer.compare(remaining, other.remaining);
		return order;
	}
}
