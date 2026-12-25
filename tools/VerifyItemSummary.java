package com.example.aif;

import java.util.TreeMap;

/** Standalone checks; no Minecraft runtime or test framework required.
 * Compile with ItemSummary.java and run com.example.aif.VerifyItemSummary using Java 25.
 */
public final class VerifyItemSummary {
	private static void equal(Object expected, Object actual) {
		if (!expected.equals(actual)) {
			throw new AssertionError("Expected " + expected + ", got " + actual);
		}
	}

	public static void main(String[] args) {
		String id = "minecraft:diamond_pickaxe";
		ItemSummary full = ItemSummary.fromDamage(id, 1561, 0);
		ItemSummary worn = ItemSummary.fromDamage(id, 1561, 561);
		equal(id + " 1 耐久：1561/1561\n", full.line(1));
		equal(id + " 1 耐久：1000/1561\n", worn.line(1));
		equal("minecraft:stone 64\n", ItemSummary.fromDamage("minecraft:stone", 0, 0).line(64));
		equal(0, ItemSummary.fromDamage(id, 1561, 1561).remaining());
		equal(0, ItemSummary.fromDamage(id, 1561, Integer.MAX_VALUE).remaining());
		equal(1561, ItemSummary.fromDamage(id, 1561, Integer.MIN_VALUE).remaining());
		equal(0, ItemSummary.fromDamage(id, -1, -10).remaining());

		var counts = new TreeMap<ItemSummary, Integer>();
		equal(true, counts.isEmpty());
		counts.merge(full, 1, Integer::sum);
		counts.merge(worn, 1, Integer::sum);
		counts.merge(ItemSummary.fromDamage(id, 1561, 561), 1, Integer::sum);
		equal(2, counts.size());
		equal(2, counts.get(worn));
		equal(worn, counts.firstKey());
		StringBuilder text = new StringBuilder();
		counts.forEach((item, count) -> text.append(item.line(count)));
		equal(id + " 2 耐久：1000/1561\n" + id + " 1 耐久：1561/1561\n", text.toString());
		counts.put(ItemSummary.fromDamage(id, 100, 0), 1);
		equal(100, counts.firstKey().maximum());
		counts.put(ItemSummary.fromDamage("minecraft:apple", 0, 0), 1);
		equal("minecraft:apple", counts.firstKey().id());
		System.out.println("ItemSummary checks passed");
	}
}
