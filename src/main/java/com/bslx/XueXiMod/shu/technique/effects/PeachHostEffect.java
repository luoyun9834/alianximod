package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.status.wood.peach.PeachCastBalance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 桃花宿主都走各自的条件释放，效果本身不再二次扣费。 */
public final class PeachHostEffect implements TechniqueEffect {
    private final String techniqueId;

    public PeachHostEffect(String techniqueId) {
        this.techniqueId = techniqueId;
    }

    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        if (player == null || technique == null || !techniqueId.equals(technique.getId())) {
            return;
        }
    }

    public static TechniqueEffect flying() {
        return new PeachHostEffect(PeachCastBalance.FLYING);
    }

    public static TechniqueEffect gathered() {
        return new PeachHostEffect(PeachCastBalance.GATHERED);
    }

    public static TechniqueEffect crimson() {
        return new PeachHostEffect(PeachCastBalance.CRIMSON);
    }

    public static TechniqueEffect returning() {
        return new PeachHostEffect(PeachCastBalance.RETURNING);
    }

    public static TechniqueEffect wuling() {
        return new PeachHostEffect(PeachCastBalance.WULING);
    }

    public static TechniqueEffect kurong() {
        return new PeachHostEffect(PeachCastBalance.KURONG);
    }
}
