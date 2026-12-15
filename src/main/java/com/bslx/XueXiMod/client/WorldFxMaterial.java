package com.bslx.XueXiMod.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;

import java.util.Optional;
import java.util.function.Function;

/** World meshes retain their original material for outlines, inventory and first-person draws. */
public final class WorldFxMaterial extends RenderType {
    final RenderType original;
    final Kind kind;

    enum Kind {
        LIT("rendertype_entity_translucent", DefaultVertexFormat.NEW_ENTITY),
        EMISSIVE("rendertype_entity_translucent_emissive", DefaultVertexFormat.NEW_ENTITY),
        MIST("rendertype_entity_translucent_mist", DefaultVertexFormat.NEW_ENTITY),
        UNLIT("position_color_tex", DefaultVertexFormat.POSITION_COLOR_TEX),
        BEAM("rendertype_beacon_beam", DefaultVertexFormat.BLOCK);

        final String source;
        final VertexFormat format;

        Kind(String source, VertexFormat format) {
            this.source = source;
            this.format = format;
        }
    }

    private static final Function<ResourceLocation, RenderType> LIT = Util.memoize(
            texture -> wrap(RenderType.entityTranslucent(texture), Kind.LIT));
    private static final Function<ResourceLocation, RenderType> LIT_CULL = Util.memoize(
            texture -> wrap(RenderType.entityTranslucentCull(texture), Kind.LIT));
    private static final Function<ResourceLocation, RenderType> EMISSIVE = Util.memoize(
            texture -> wrap(RenderType.entityTranslucentEmissive(texture), Kind.EMISSIVE));
    private static final Function<ResourceLocation, RenderType> BEAM = Util.memoize(
            texture -> wrap(RenderType.beaconBeam(texture, true), Kind.BEAM));

    private WorldFxMaterial(RenderType original, Kind kind) {
        super("xueximod_world_fx_" + kind.source, original.format(), original.mode(), original.bufferSize(),
                original.affectsCrumbling(), true, original::setupRenderState, original::clearRenderState);
        this.original = original;
        this.kind = kind;
    }

    static RenderType wrap(RenderType original, Kind kind) {
        return new WorldFxMaterial(original, kind);
    }

    public static RenderType lit(ResourceLocation texture) {
        return LIT.apply(texture);
    }

    static RenderType litCull(ResourceLocation texture) {
        return LIT_CULL.apply(texture);
    }

    public static RenderType emissive(ResourceLocation texture) {
        return EMISSIVE.apply(texture);
    }

    static RenderType beamHalo(ResourceLocation texture) {
        return BEAM.apply(texture);
    }

    @Override
    public Optional<RenderType> outline() {
        return original.outline();
    }

    @Override
    public void end(BufferBuilder builder, VertexSorting sorting) {
        if (!WorldFxPass.record(this, builder)) {
            original.end(builder, sorting);
        }
    }
}
