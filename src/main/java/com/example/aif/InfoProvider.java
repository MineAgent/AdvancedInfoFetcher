// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

/**
 * Source of the text returned by {@code GET /info}, {@code GET /inventory}, {@code GET /msg},
 * {@code GET /sound}, {@code GET /allsound}, {@code GET /world} and {@code GET /block}.
 * Implementations decide how the data is gathered; the HTTP layer does not care.
 */
public interface InfoProvider {
	/**
	 * @return the body for {@code GET /info} (player state plus the targeted block), or
	 *         {@code null} when no world/player is loaded
	 */
	String info();

	/**
	 * @return the body for {@code GET /inventory} (main inventory + offhand + armor), or
	 *         {@code null} when no world/player is loaded
	 */
	String inventory();

	/**
	 * Returns the chat messages collected since the previous call and forgets them, which is what
	 * makes {@code GET /msg} report only what is new.
	 *
	 * @return the body for {@code GET /msg}, one message per line, or an empty string when nothing
	 *         new arrived
	 */
	String messages();

	/**
	 * Returns the non-background subtitle sounds within the requested window and forgets the
	 * whole sound queue, which is what makes {@code GET /sound} report only what is new.
	 *
	 * @param windowSeconds 5, 10 or 30
	 * @return the body for {@code GET /sound}, one played sound per line, or an empty string when
	 *         nothing was output
	 */
	String sounds(int windowSeconds);

	/**
	 * Like {@link #sounds(int)} but includes background sounds too. Both methods share one queue, so
	 * whichever is called first consumes the backlog for the other.
	 *
	 * @param windowSeconds 5, 10 or 30
	 * @return the body for {@code GET /allsound}, one played sound per line, or an empty string
	 *         when nothing was output
	 */
	String allSounds(int windowSeconds);

	/**
	 * @return the body for {@code GET /world} (dimension, time, weather), or {@code null} when no
	 *         world/player is loaded
	 */
	String world();

	/**
	 * Looks up the block state at one position in the client's current dimension. A lookup must
	 * never load a chunk or change the world.
	 *
	 * @return the block text, or the reason it could not be read; air is a successful lookup
	 */
	BlockLookup blockAt(int x, int y, int z);

	/** @return true when the game is up and the data can be gathered */
	boolean isReady();

	/** @return a human readable reason why {@link #isReady()} is false */
	String unavailableReason();
}
