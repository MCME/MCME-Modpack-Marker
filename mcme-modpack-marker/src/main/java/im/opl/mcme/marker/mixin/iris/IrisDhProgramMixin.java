package im.opl.mcme.marker.mixin.iris;

import com.llamalad7.mixinextras.sugar.Local;
import im.opl.mcme.marker.iris.IrisTerrain;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The shaders Iris has made of a shader pack's program for Distant Horizons'
 * LODs, as TransformPatcher.patchDHTerrain hands them over - name is the
 * program's, such as dh_terrain - get MCME's edits for them (see
 * {@link IrisTerrain#patchLod}). Iris 1.12 (26.4) builds them in
 * IrisDhProgram's constructor, where 1.11 had IrisLodRenderProgram.createProgram:
 * local 8 holds the stages, local 7 the program's name.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.compat.dh.IrisDhProgram", remap = false)
public abstract class IrisDhProgramMixin {
	@ModifyVariable(method = "<init>", at = @At(value = "STORE", ordinal = 0), index = 8, require = 0)
	private Map<Object, String> mcme$lod(Map<Object, String> transformed, @Local(index = 7) String name) {
		return IrisTerrain.patchLod(name, transformed);
	}
}
