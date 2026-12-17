package com.bslx.XueXiMod.client.umbrella;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.network.UmbrellaVisual;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 单独的低优先级架势，剑技和主动作可覆盖。开合只跟随装备，连放只更新点诀与亮度。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class UmbrellaPose implements IAnimation {
    private static final ResourceLocation STANCE = ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "umbrella/stance");
    private static final ResourceLocation DRAW = ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "umbrella/draw");
    private final AbstractClientPlayer owner;
    private KeyframeAnimationPlayer motion;
    private KeyframeAnimationPlayer draw;
    private int visible;
    private boolean held;
    private int releaseTail;
    private float previousOpen;
    private float open;
    private float previousCast;
    private float cast;
    private float previousGlow;
    private float glow;
    private float previousTurn;
    private float turn;
    private boolean carrying;
    private boolean initialized;

    private UmbrellaPose(AbstractClientPlayer owner) {
        this.owner = owner;
    }

    public static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(STANCE, 900, UmbrellaPose::new);
    }

    static UmbrellaPose of(AbstractClientPlayer player) {
        IAnimation animation = PlayerAnimationAccess.getPlayerAssociatedData(player).get(STANCE);
        return animation instanceof UmbrellaPose pose ? pose : null;
    }

    public static void receive(UmbrellaVisual packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(packet.entityId()) instanceof AbstractClientPlayer player)) return;
        UmbrellaPose pose = of(player);
        if (pose == null) return;
        pose.visible = packet.style();
        if (pose.held && !packet.channeling()) pose.releaseTail = 8;
        pose.held = packet.channeling();
        if (packet.pulse()) {
            pose.glow = Math.min(1, pose.glow + .85F);
            pose.releaseTail = 8;
        }
    }

    @SubscribeEvent
    public static void update(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof AbstractClientPlayer player) {
            UmbrellaPose pose = of(player);
            if (pose != null) pose.advance();
        }
    }

    private void advance() {
        boolean inHand = StaffItem.holds(owner.getMainHandItem());
        if (!initialized) {
            open = inHand ? 1 : 0;
            initialized = true;
        }
        carrying = inHand;
        previousOpen = open;
        previousCast = cast;
        previousGlow = glow;
        previousTurn = turn;
        open = Mth.approach(open, inHand ? 1 : 0, 1F / 9);
        if (!inHand) {
            releaseTail = 0;
            glow = 0;
            cast = 0;
        } else {
            boolean casting = held || releaseTail > 0;
            if (releaseTail > 0) --releaseTail;
            cast = Mth.approach(cast, casting ? 1 : 0, casting ? .32F : .20F);
            glow *= .82F;
            if (glow < .01F) glow = 0;
            turn += cast * (1.7F + glow);
            if (turn >= 360) {
                turn -= 360;
                previousTurn -= 360;
            }
        }
    }

    float open(float partial) {
        return Mth.lerp(partial, previousOpen, open);
    }

    float cast(float partial) {
        return Mth.lerp(partial, previousCast, cast);
    }

    float glow(float partial) {
        return Mth.lerp(partial, previousGlow, glow);
    }

    float turn(float partial) {
        return Mth.lerp(partial, previousTurn, turn);
    }

    // 同一条取伞轨按开合进度采样，快速切回可从中途反向播放。
    private Vec3f mainArm(TransformType type, float partial) {
        float frame = open(partial) * 9;
        if (frame < 9) {
            KeyframeAnimation clip = PlayerAnimationRegistry.getAnimation(DRAW);
            if (clip != null) {
                int tick = Mth.floor(frame);
                if (draw == null || draw.getData() != clip || draw.getCurrentTick() != tick) {
                    draw = new KeyframeAnimationPlayer(clip, tick);
                }
                draw.setupAnim(frame - tick);
                return draw.get3DTransform("rightArm", type, frame - tick, Vec3f.ZERO);
            }
        }
        return motion == null ? Vec3f.ZERO : motion.get3DTransform("rightArm", type, partial, Vec3f.ZERO);
    }

    /** 从模板的肩、肘到掌心分别为 4 和 6 像素。手够到握把之前，伞仍留在背扣上。 */
    org.joml.Vector3f grip(float partial) {
        if (open(partial) <= 2F / 9) return new org.joml.Vector3f(6, .17F, 4.97F);
        if (motion == null && open(partial) >= 1) return new org.joml.Vector3f(6, -2.4F, -8.8F);
        Vec3f rotation = mainArm(TransformType.ROTATION, partial);
        float pitch = rotation.getX();
        float forearm = pitch + mainArm(TransformType.BEND, partial).getY();
        float roll = rotation.getZ();
        float height = -4 * Mth.cos(pitch) - 6 * Mth.cos(forearm);
        return new org.joml.Vector3f(5 + Mth.cos(roll) - height * Mth.sin(roll),
                -2 + Mth.sin(roll) + height * Mth.cos(roll), 4 * Mth.sin(pitch) + 6 * Mth.sin(forearm));
    }

    int style() {
        int main = UmbrellaVisual.styleOf(owner.getMainHandItem());
        return main != 0 ? main : StaffItem.holds(owner.getOffhandItem()) ? 0 : visible;
    }

    @Override
    public boolean isActive() {
        return (carrying || open > 0 && owner.getMainHandItem().isEmpty()) && !owner.isSpectator()
                && !owner.isSleeping() && owner.isAlive();
    }

    @Override
    public void setupAnim(float partial) {
        KeyframeAnimation clip = PlayerAnimationRegistry.getAnimation(STANCE);
        if (clip == null) {
            motion = null;
            return;
        }
        if (motion == null || motion.getData() != clip) motion = new KeyframeAnimationPlayer(clip);
        motion.setupAnim(partial);
    }

    @Override
    public void tick() {
        if (motion != null) motion.tick();
    }

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float partial, Vec3f original) {
        if (motion == null || type == TransformType.POSITION
                || !("rightArm".equals(part) || "leftArm".equals(part))) return original;
        boolean main = "rightArm".equals(part) == (owner.getMainArm() == HumanoidArm.RIGHT);
        if (!main && !owner.getOffhandItem().isEmpty()) return original;
        float progress = open(partial);
        float weight = main ? Math.min(1, progress * 9) : cast(partial);
        if (weight <= 0) return original;
        Vec3f target = main ? mainArm(type, partial) : motion.get3DTransform("leftArm", type, partial, Vec3f.ZERO);
        if (type == TransformType.ROTATION) {
            float lift = main ? 0 : -5 * glow(partial);
            target = new Vec3f(target.getX() + lift * Mth.DEG_TO_RAD, target.getY(),
                    main && owner.getMainArm() == HumanoidArm.LEFT ? -target.getZ() : target.getZ());
        }
        return original.scale(1 - weight).add(target.scale(weight));
    }
}
