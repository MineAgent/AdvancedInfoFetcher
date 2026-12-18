// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import java.util.Objects;

/**
 * Outcome of looking up the block at one position.
 *
 * <p>A {@code null} body was not enough: "no world", "outside the build height" and "the chunk is
 * not loaded" need different HTTP responses, and none of them may be confused with air.</p>
 */
public record BlockLookup(Status status, String body) {
	public enum Status {
		FOUND,
		NO_WORLD,
		OUT_OF_BOUNDS,
		CHUNK_NOT_LOADED,
		FAILED
	}

	public BlockLookup {
		Objects.requireNonNull(status, "status");
		if (status == Status.FOUND) {
			Objects.requireNonNull(body, "body");
		} else if (body != null) {
			throw new IllegalArgumentException("only FOUND carries a body");
		}
	}

	public static BlockLookup found(String body) {
		return new BlockLookup(Status.FOUND, body);
	}

	public static BlockLookup noWorld() {
		return new BlockLookup(Status.NO_WORLD, null);
	}

	public static BlockLookup outOfBounds() {
		return new BlockLookup(Status.OUT_OF_BOUNDS, null);
	}

	public static BlockLookup chunkNotLoaded() {
		return new BlockLookup(Status.CHUNK_NOT_LOADED, null);
	}

	public static BlockLookup failed() {
		return new BlockLookup(Status.FAILED, null);
	}
}
