package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.XueXiMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 只读的联动计数。挂到已有 /shu 根下，不改原命令类。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WorldStatsCommand {
    private WorldStatsCommand() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> stats = Commands.literal("worldstats")
                .requires(source -> source.hasPermission(2))
                .executes(context -> report(context.getSource()));
        CommandNode<CommandSourceStack> shu = event.getDispatcher().getRoot().getChild("shu");
        if (shu != null) {
            shu.addChild(stats.build());
            return;
        }
        event.getDispatcher().register(Commands.literal("shu")
                .requires(source -> source.hasPermission(2))
                .then(stats));
    }

    private static int report(CommandSourceStack source) {
        String text = WorldReactions.statusText();
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
