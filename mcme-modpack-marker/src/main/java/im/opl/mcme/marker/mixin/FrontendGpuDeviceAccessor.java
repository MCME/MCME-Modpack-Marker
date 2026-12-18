package im.opl.mcme.marker.mixin;

import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The backend behind the game's device: OpenGL's or Vulkan's (26.4, iris/GlState). */
@Mixin(FrontendGpuDevice.class)
public interface FrontendGpuDeviceAccessor {
	@Accessor("backend")
	GpuDeviceBackend mcme$backend();
}
