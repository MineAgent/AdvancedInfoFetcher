// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import com.mojang.blaze3d.audio.ListenerTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Turns a started sound instance into a {@link SoundLog} entry.
 *
 * <p>Only sounds whose already-resolved sound event has a non-empty subtitle are recorded. This
 * mirrors what the vanilla subtitle overlay displays, but does not depend on subtitles being
 * enabled in the client options.</p>
 */
public final class SoundRecorder {
	private SoundRecorder() {
	}

	/**
	 * Records one sound that the engine has just started. Must be called on the client thread.
	 *
	 * <p>Reads the sound event resolved by {@code SoundEngine#play}; resolving the instance again
	 * could pick a different audio file and is deliberately avoided.</p>
	 */
	public static void record(SoundInstance sound) {
		if (sound == null) {
			return;
		}

		WeighedSoundEvents event = sound.getSoundEvent();
		if (event == null) {
			return;
		}

		Component subtitle = event.getSubtitle();
		if (subtitle == null) {
			return;
		}

		String text = subtitle.getString();
		if (text.isEmpty()) {
			return;
		}

		SoundLog.INSTANCE.add(text, directionAt(sound), sound.getIdentifier().toString());
	}

	/**
	 * Classifies the sound with the same two dot products used by {@code SubtitleOverlay}. Sounds
	 * in the front cone (forward projection above 0.5) get no arrow in vanilla and are reported as
	 * center; otherwise the listener-right projection selects right or left, and a zero projection
	 * (for example directly above or at the listener) is also center.
	 */
	private static SoundLog.Direction directionAt(SoundInstance sound) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.getSoundManager() == null) {
			return SoundLog.Direction.CENTER;
		}

		ListenerTransform listener = minecraft.getSoundManager().getListenerTransform();
		if (listener == null) {
			return SoundLog.Direction.CENTER;
		}

		Vec3 source = new Vec3(sound.getX(), sound.getY(), sound.getZ());
		Vec3 fromListener = source.subtract(listener.position()).normalize();

		if (listener.forward().dot(fromListener) > 0.5) {
			return SoundLog.Direction.CENTER;
		}

		double side = listener.right().dot(fromListener);
		if (side > 0.0) {
			return SoundLog.Direction.RIGHT;
		}
		if (side < 0.0) {
			return SoundLog.Direction.LEFT;
		}
		return SoundLog.Direction.CENTER;
	}
}
