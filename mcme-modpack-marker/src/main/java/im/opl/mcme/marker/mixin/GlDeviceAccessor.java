package im.opl.mcme.marker.mixin;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** OpenGL's state cache, which the game keeps per device since 26.4 (iris/GlState); GlDevice isn't public. */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlDevice")
public interface GlDeviceAccessor {
	@Accessor("stateManager")
	GlStateManager mcme$stateManager();
}
