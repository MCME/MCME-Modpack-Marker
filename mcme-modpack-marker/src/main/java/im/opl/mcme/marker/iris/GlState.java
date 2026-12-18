package im.opl.mcme.marker.iris;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import im.opl.mcme.marker.mixin.FrontendGpuDeviceAccessor;
import im.opl.mcme.marker.mixin.GlDeviceAccessor;

/**
 * The game's OpenGL state cache. Since 26.4 it belongs to the device rather
 * than being static, and the game may run on Vulkan instead (the default),
 * where there is none: then null, and what draws with OpenGL doesn't draw.
 * State the cache tracks (depth, blend, cull, scissor, textures, framebuffers)
 * has to go through it, or the game skips setting it again afterwards.
 */
final class GlState {
	private GlState() {
	}

	static GlStateManager get() {
		if (!(RenderSystem.tryGetDevice() instanceof FrontendGpuDeviceAccessor device)) return null;
		return device.mcme$backend() instanceof GlDeviceAccessor gl ? gl.mcme$stateManager() : null;
	}
}
