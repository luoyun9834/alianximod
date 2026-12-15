package com.bslx.XueXiMod.client.peach;

import java.util.UUID;

import com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/**
 * 本机灼灼桃花第一人称的动作选择。
 * 抚剑跟开启时刻；三式和催花只跟这一次已确认的普攻，停手后回到待机。
 */
public final class PeachFirstPersonAction {
    public enum Form {
        NONE,
        STROKE,
        IDLE,
        SWING,
        RISING,
        SWEEP,
        POINT,
        BLOOM
    }

    public record View(Form form, float seconds) {
    }

    private static Form clip = Form.NONE;
    private static double clipStart;
    private static float clipOffset;
    private static UUID clipAction;
    private static Form queued = Form.NONE;
    private static float queueAt;
    private static float queueOffset;
    private static UUID queuedAction;
    private static long enchantStart = Long.MIN_VALUE;

    private PeachFirstPersonAction() {
    }

    public static void accept(PeachFirstPersonSwingPacket packet) {
        LocalPlayer player = local();
        if (packet == null || !packet.valid() || player == null || !player.getUUID().equals(packet.ownerId())
                || !currentMainSwing(player)) {
            return;
        }
        if (packet.actionId().equals(clipAction) || packet.actionId().equals(queuedAction)) {
            return;
        }
        Form next = form(packet);
        if (!attack(next)) {
            return;
        }
        double now = now(0.0F);
        float played = played(now);
        if (clip == Form.RISING && next == Form.SWEEP && played <= seam(47.0F)) {
            queue(next, seam(47.0F), seam(8.0F), packet.actionId(), now);
            return;
        }
        if (clip == Form.SWEEP && next == Form.POINT && played <= seam(45.0F)) {
            queue(next, seam(45.0F), seam(10.0F), packet.actionId(), now);
            return;
        }
        begin(next, 0.0F, packet.actionId(), now);
    }

    public static View view(Player player, float partialTick) {
        Form form = select(player, partialTick);
        if (form == Form.STROKE) {
            return new View(form, PeachZhuozhuoStroke.seconds(player, partialTick));
        }
        if (form == Form.IDLE || attack(form)) {
            return new View(form, played(now(partialTick)));
        }
        return new View(form, 0.0F);
    }

    public static Form sample(Player player, float partialTick) {
        return view(player, partialTick).form();
    }

    public static String clipName(Form form) {
        return switch (form) {
            case STROKE -> "present";
            case IDLE -> "idle";
            case RISING -> "rise";
            case SWEEP -> "cross";
            case POINT -> "point";
            case BLOOM -> "bloom";
            default -> null;
        };
    }

    public static void reset() {
        clearPlayback();
        enchantStart = Long.MIN_VALUE;
    }

    private static Form select(Player player, float partialTick) {
        LocalPlayer local = local();
        if (!(player instanceof LocalPlayer) || player != local || !PeachZhuozhuoStroke.activeFor(local)
                || !PeachZhuozhuoState.holdsBoundSword(local)) {
            clearPlayback();
            return Form.NONE;
        }
        long started = PeachZhuozhuoStroke.enchantmentStart(local);
        if (started != enchantStart) {
            enchantStart = started;
            clearPlayback();
        }
        double now = now(partialTick);
        advance(local, now, partialTick);
        if (currentMainSwing(local) && (clip == Form.NONE || clip == Form.STROKE || clip == Form.IDLE)) {
            return Form.SWING;
        }
        return clip == Form.NONE ? Form.STROKE : clip;
    }

    private static void advance(Player player, double now, float partialTick) {
        if (attack(clip)) {
            float played = played(now);
            if (queued != Form.NONE && played >= queueAt) {
                begin(queued, queueOffset, queuedAction, now);
                played = played(now);
            }
            if (played >= duration(clip)) {
                begin(Form.IDLE, 0.0F, null, now);
            }
            return;
        }
        float present = duration(Form.STROKE);
        if (present <= 0.0F) {
            present = 3.45F;
        }
        if (PeachZhuozhuoStroke.seconds(player, partialTick) < present) {
            clip = Form.STROKE;
            return;
        }
        if (clip != Form.IDLE) {
            begin(Form.IDLE, 0.0F, null, now);
        }
    }

    private static void queue(Form form, float at, float offset, UUID action, double now) {
        queued = form;
        queueAt = at;
        queueOffset = offset;
        queuedAction = action;
        if (played(now) >= at) {
            begin(form, offset, action, now);
        }
    }

    private static void begin(Form form, float offset, UUID action, double now) {
        clip = form;
        clipStart = now;
        clipOffset = offset;
        clipAction = action;
        queued = Form.NONE;
        queueAt = 0.0F;
        queueOffset = 0.0F;
        queuedAction = null;
    }

    private static float played(double now) {
        return clipOffset + (float) ((now - clipStart) / 20.0D);
    }

    private static float duration(Form form) {
        String clipName = clipName(form);
        float duration = clipName == null ? 0.0F : PeachZhuozhuoFpTrack.duration(clipName);
        if (duration > 0.0F) {
            return duration;
        }
        return switch (form) {
            case STROKE -> 3.45F;
            case IDLE -> 0.025F;
            case RISING -> 1.475F;
            case SWEEP -> 1.425F;
            case POINT -> 1.25F;
            case BLOOM -> 2.15F;
            default -> 0.0F;
        };
    }

    private static float seam(float frame) {
        return frame / Math.max(1.0F, PeachZhuozhuoFpTrack.fps());
    }

    private static Form form(PeachFirstPersonSwingPacket packet) {
        if (packet.form() == PeachFirstPersonSwingPacket.BLOOM) {
            return Form.BLOOM;
        }
        if (packet.form() != PeachFirstPersonSwingPacket.BRANCH) {
            return Form.SWING;
        }
        return switch (packet.branches()) {
            case 0 -> Form.RISING;
            case 1 -> Form.SWEEP;
            case 2 -> Form.POINT;
            default -> Form.SWING;
        };
    }

    private static boolean attack(Form form) {
        return form == Form.RISING || form == Form.SWEEP || form == Form.POINT || form == Form.BLOOM;
    }

    private static boolean currentMainSwing(LocalPlayer player) {
        return player.swinging && player.swingingArm == InteractionHand.MAIN_HAND && player.swingTime >= 0;
    }

    private static double now(float partialTick) {
        LocalPlayer player = local();
        return player == null || player.level() == null ? 0.0D : player.level().getGameTime() + partialTick;
    }

    private static LocalPlayer local() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.player;
    }

    private static void clearPlayback() {
        clip = Form.NONE;
        clipStart = 0.0D;
        clipOffset = 0.0F;
        clipAction = null;
        queued = Form.NONE;
        queueAt = 0.0F;
        queueOffset = 0.0F;
        queuedAction = null;
    }
}
