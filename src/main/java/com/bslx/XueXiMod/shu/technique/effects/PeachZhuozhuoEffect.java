package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.TechniqueCastContext;
import com.bslx.XueXiMod.shu.technique.TechniqueEffect;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoBalance;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 灼灼桃花的开启和主动解除。费用与冷却都在状态里结算，不走普通附魔。 */
public final class PeachZhuozhuoEffect implements TechniqueEffect {
    @Override
    public void execute(ServerPlayer player, Technique technique, ItemStack weapon, TechniqueCastContext cast) {
        if (player == null || technique == null || !PeachZhuozhuoBalance.TECHNIQUE_ID.equals(technique.getId())) {
            return;
        }
        PeachZhuozhuoState.tryToggle(player);
    }
}
