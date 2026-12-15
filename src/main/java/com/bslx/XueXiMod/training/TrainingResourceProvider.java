package com.bslx.XueXiMod.training;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.List;

/** 试炼傀儡右键资源栏的一项。每次查询只读，不得消费或改写资源。 */
public interface TrainingResourceProvider {
    List<Component> lines(ServerPlayer clicker, TrainingDummyEntity target, @Nullable ServerLevel level);
}
