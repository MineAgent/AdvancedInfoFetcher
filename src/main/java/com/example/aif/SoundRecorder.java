// SPDX-License-Identifier: LGPL-3.0-only
// Copyright (C) 2026 MineAgent

package com.example.aif;

import java.lang.reflect.Method;
import com.mojang.blaze3d.audio.ListenerTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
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
	/**
	 * Both methods return the sound event resolved for an instance, but the API moved between the
	 * supported versions: 26.2 exposes {@code SoundInstance#resolve(SoundManager)}, while 26.3 renamed
	 * that to {@code #getOrResolve(SoundManager)} and added the cached {@code #getSoundEvent()}.
	 * Looking them up reflectively keeps one jar working on both versions.
	 */
	private static final Method GET_SOUND_EVENT = publicMethod(SoundInstance.class, "getSoundEvent");
	private static final Method RESOLVE =
			publicMethod(SoundInstance.class, "resolve", SoundManager.class);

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

		WeighedSoundEvents event = resolvedEvent(sound);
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

	private static WeighedSoundEvents resolvedEvent(SoundInstance sound) {
		Minecraft minecraft = Minecraft.getInstance();
		SoundManager soundManager = minecraft == null ? null : minecraft.getSoundManager();

		if (GET_SOUND_EVENT != null) {
			return invoke(GET_SOUND_EVENT, sound);
		}

		if (RESOLVE != null && soundManager != null) {
			return invoke(RESOLVE, sound, soundManager);
		}

		return null;
	}

	private static Method publicMethod(Class<?> type, String name, Class<?>... parameters) {
		try {
			return type.getMethod(name, parameters);
		} catch (NoSuchMethodException missing) {
			return null;
		}
	}

	private static WeighedSoundEvents invoke(Method method, SoundInstance sound, Object... arguments) {
		try {
			return (WeighedSoundEvents) method.invoke(sound, arguments);
		} catch (ReflectiveOperationException exception) {
			// A failed subtitle lookup must never take the client down.
			return null;
		}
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
