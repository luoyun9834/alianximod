package com.bslx.XueXiMod.event;

import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.DaojueChargeStaff;
import com.bslx.XueXiMod.keybind.ModKeyBindings;
import com.bslx.XueXiMod.training.TrainingDummyInteraction;
import com.bslx.XueXiMod.training.TrainingUseGuard;
import com.bslx.XueXiMod.network.BoundSkillSyncPacket;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.SkillAssemblyPacket;
import com.bslx.XueXiMod.network.SkillUsePacket;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.effects.SwordFlightEffect;
import com.bslx.XueXiMod.shu.technique.sword.SwordEntity;
import com.bslx.XueXiMod.skill.Skill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;

import java.util.UUID;

public class SkillHotkeyHandler {

    private static boolean useHeld = false;
    private static boolean slot2Held = false;
    private static boolean slot3Held = false;
    private static boolean slot4Held = false;
    private static boolean usePhysical = false;
    private static boolean useViewCancelled = false;
    private static final TrainingUseGuard USE_VIEW_GUARD = new TrainingUseGuard();
    private static boolean slot2Physical = false;
    private static boolean slot3Physical = false;
    private static boolean slot4Physical = false;
    private static boolean wasShuGuiDown = false;
    private static boolean daojueChargeLatched = false;
    private static boolean inputSuspended = false;

    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options == null) return;

        ItemStack mainHand = minecraft.player.getItemInHand(InteractionHand.MAIN_HAND);
        boolean markedCharge = DaojueChargeStaff.marked(mainHand);
        if (minecraft.screen != null || !minecraft.isWindowActive()) {
            if (!inputSuspended) {
                inputSuspended = true;
                if (useHeld && daojueChargeLatched) {
                    sendGesture(0, SkillUsePacket.GESTURE_CANCEL);
                    useHeld = false;
                    daojueChargeLatched = false;
                }
                suspendOpenHolds();
            }
            wasShuGuiDown = true;
            return;
        }
        inputSuspended = false;

        boolean canRelease = SkillCarrier.canRelease(mainHand);
        boolean staff = StaffItem.holds(mainHand);
        boolean empty = mainHand.isEmpty();

        boolean shuGuiDown = ModKeyBindings.OPEN_SHU_GUI.isDown();
        if (shuGuiDown && !wasShuGuiDown && canRelease) {
            ModNetwork.CHANNEL.sendToServer(new SkillAssemblyPacket(
                    SkillAssemblyPacket.ACTION_OPEN, -1, -1, -1));
        }
        wasShuGuiDown = shuGuiDown;

        boolean useDown = minecraft.options.keyUse.isDown();
        if (!useDown) {
            daojueChargeLatched = false;
        } else if (!useHeld && markedCharge) {
            daojueChargeLatched = true;
        }
        boolean viewDummy = TrainingDummyInteraction.blocksEmptyCast(mainHand, minecraft.hitResult);
        boolean viewLatched = USE_VIEW_GUARD.latched();
        boolean suppressUse = USE_VIEW_GUARD.consume(viewDummy, useDown);
        if (suppressUse) {
            if (useHeld) {
                sendGesture(0, SkillUsePacket.GESTURE_CANCEL);
                useHeld = false;
                useViewCancelled = true;
            }
            usePhysical = true;
        } else {
            if (!useDown && viewLatched && !useViewCancelled) {
                usePhysical = false;
            }
            if (!useDown) {
                useViewCancelled = false;
            }
            syncHold(0, useDown, !viewDummy && (daojueChargeLatched || castAllowed(minecraft, 0, canRelease, staff, empty)));
        }

        boolean slot2Down = ModKeyBindings.SKILL_SLOT_2.isDown();
        syncHold(1, !staff && slot2Down, castAllowed(minecraft, 1, canRelease, false, empty));

        boolean slot3Down = ModKeyBindings.SKILL_SLOT_3.isDown();
        syncHold(2, !staff && slot3Down, castAllowed(minecraft, 2, canRelease, false, empty));

        boolean slot4Down = ModKeyBindings.SKILL_SLOT_4.isDown();
        syncHold(3, !staff && slot4Down, castAllowed(minecraft, 3, canRelease, false, empty));
    }

    /** 界面或窗口失活只发一次取消。物理键仍按着，恢复后不重新开一组。 */
    private static void suspendOpenHolds() {
        if (useHeld) {
            sendGesture(0, SkillUsePacket.GESTURE_CANCEL);
            useHeld = false;
        }
        if (slot2Held) {
            sendGesture(1, SkillUsePacket.GESTURE_CANCEL);
            slot2Held = false;
        }
        if (slot3Held) {
            sendGesture(2, SkillUsePacket.GESTURE_CANCEL);
            slot3Held = false;
        }
        if (slot4Held) {
            sendGesture(3, SkillUsePacket.GESTURE_CANCEL);
            slot4Held = false;
        }
    }

    /**
     * 物理按键和释放资格分开。
     * 资格临时消失发取消，恢复后仍按住不会变成新按下；物理松开才发松手，取消过也一样。
     */
    private static void syncHold(int slot, boolean physicallyDown, boolean eligible) {
        boolean wantHold = physicallyDown && eligible;
        boolean held = holdFlag(slot);
        boolean physical = physicalFlag(slot);
        if (wantHold == held && physicallyDown == physical) {
            return;
        }
        if (!wantHold && physicallyDown) {
            sendGesture(slot, SkillUsePacket.GESTURE_CANCEL);
            setHoldFlag(slot, false);
            setPhysicalFlag(slot, true);
            return;
        }
        if (slot == 0 && !wantHold && daojueChargeLatched) {
            sendGesture(slot, SkillUsePacket.GESTURE_DROP);
            daojueChargeLatched = false;
            setHoldFlag(slot, false);
            setPhysicalFlag(slot, false);
            return;
        }
        if (slot == 0 && wantHold && daojueChargeLatched) {
            sendGesture(slot, SkillUsePacket.GESTURE_HOLD);
            setHoldFlag(slot, true);
            return;
        }
        int gesture = wantHold ? SkillUsePacket.GESTURE_HOLD : SkillUsePacket.GESTURE_DROP;
        sendGesture(slot, gesture);
        setHoldFlag(slot, wantHold);
        setPhysicalFlag(slot, physicallyDown);
    }

    private static void sendGesture(int slot, int gesture) {
        ModNetwork.CHANNEL.sendToServer(new SkillUsePacket(slot, gesture));
    }

    private static boolean holdFlag(int slot) {
        return switch (slot) {
            case 0 -> useHeld;
            case 1 -> slot2Held;
            case 2 -> slot3Held;
            default -> slot4Held;
        };
    }

    private static boolean physicalFlag(int slot) {
        return switch (slot) {
            case 0 -> usePhysical;
            case 1 -> slot2Physical;
            case 2 -> slot3Physical;
            default -> slot4Physical;
        };
    }

    private static void setHoldFlag(int slot, boolean held) {
        switch (slot) {
            case 0 -> useHeld = held;
            case 1 -> slot2Held = held;
            case 2 -> slot3Held = held;
            default -> slot4Held = held;
        }
    }

    private static void setPhysicalFlag(int slot, boolean held) {
        switch (slot) {
            case 0 -> usePhysical = held;
            case 1 -> slot2Physical = held;
            case 2 -> slot3Physical = held;
            default -> slot4Physical = held;
        }
    }

    /** 手持剑或法杖照旧。空手操纵默认要求世界里有自己的剑；御剑改由背包真剑来源放行。 */
    private static boolean castAllowed(Minecraft minecraft, int slot, boolean carrier, boolean staff, boolean empty) {
        if (staff) {
            return slot == 0;
        }
        if (carrier) {
            return true;
        }
        return empty && emptyHandManipulation(minecraft, slot);
    }

    private static boolean emptyHandManipulation(Minecraft minecraft, int slot) {
        Skill skill = BoundSkillSyncPacket.clientSlot(slot);
        if (skill == null || minecraft.level == null || minecraft.player == null) {
            return false;
        }
        boolean manipulates = false;
        for (Technique technique : skill.getTechniques()) {
            ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
            if (definition != null && definition.manipulatesSwordEntities()) {
                manipulates = true;
                break;
            }
        }
        if (!manipulates) {
            return false;
        }
        if (SwordFlightEffect.clientHasInventorySource(skill.getTechniques())) {
            return true;
        }
        return hasOwnedSword(minecraft);
    }

    private static boolean hasOwnedSword(Minecraft minecraft) {
        ClientLevel clientLevel = minecraft.level;
        if (clientLevel == null) {
            return false;
        }
        UUID owner = minecraft.player.getUUID();
        for (Entity entity : clientLevel.entitiesForRendering()) {
            if (entity instanceof SwordEntity sword
                    && sword.isAlive()
                    && owner.equals(sword.ownerUuid())) {
                return true;
            }
        }
        return false;
    }
}
