package com.bslx.XueXiMod.client.playeranim;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Pair;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * 只读判断当前有效手臂采样是否全部来自桃花六式专属第一人称轨。
 * 不调用 tick、setupAnim 或 get3DTransform。
 */
final class PlayerAnimFpAnchor {
    private static final Field STACK_LAYERS = field(AnimationStack.class, "layers");
    private static final Field MODIFIERS = field(ModifierLayer.class, "modifiers");
    private static final Field FADE_TIME = field(AbstractFadeModifier.class, "time");
    private static final Field FADE_BEGIN = field(AbstractFadeModifier.class, "beginAnimation");

    private PlayerAnimFpAnchor() {
    }

    static boolean exclusive(AnimationStack stack, AbstractClientPlayer owner) {
        if (stack == null) {
            return false;
        }
        boolean sawPeach = false;
        for (IAnimation layer : layers(stack)) {
            if (layer == null || !layer.isActive()) {
                continue;
            }
            Verdict verdict = inspect(layer, owner);
            if (verdict == Verdict.FOREIGN) {
                return false;
            }
            if (verdict == Verdict.PEACH) {
                sawPeach = true;
            }
        }
        return sawPeach;
    }

    private static Verdict inspect(IAnimation animation, AbstractClientPlayer owner) {
        if (animation instanceof ModifierLayer<?> layer) {
            return inspectLayer(layer, owner);
        }
        if (animation instanceof AbstractModifier modifier) {
            return inspectModifier(modifier, owner);
        }
        if (animation instanceof PlayerAnimPerspective perspective) {
            return perspective.dedicatedFp() && PlayerAnimFpPose.peach(perspective.baseId())
                    ? Verdict.PEACH : Verdict.FOREIGN;
        }
        return Verdict.FOREIGN;
    }

    private static Verdict inspectLayer(ModifierLayer<?> layer, AbstractClientPlayer owner) {
        boolean sawPeach = false;
        for (AbstractModifier modifier : modifiers(layer)) {
            if (modifier == null || !modifier.isActive()) {
                continue;
            }
            if (modifier instanceof AbstractFadeModifier fade) {
                Verdict fading = inspectFade(fade, owner);
                if (fading == Verdict.FOREIGN) {
                    return Verdict.FOREIGN;
                }
                if (fading == Verdict.PEACH) {
                    sawPeach = true;
                }
                continue;
            }
            Verdict nested = inspectModifier(modifier, owner);
            if (nested == Verdict.FOREIGN) {
                return Verdict.FOREIGN;
            }
            if (nested == Verdict.PEACH) {
                sawPeach = true;
            }
        }
        IAnimation current = layer.getAnimation();
        if (current != null && current.isActive()) {
            Verdict nested = inspect(current, owner);
            if (nested == Verdict.FOREIGN) {
                return Verdict.FOREIGN;
            }
            if (nested == Verdict.PEACH) {
                sawPeach = true;
            }
        }
        return sawPeach ? Verdict.PEACH : Verdict.NONE;
    }

    private static Verdict inspectModifier(AbstractModifier modifier, AbstractClientPlayer owner) {
        IAnimation nested = modifier.getAnim();
        if (nested == null || !nested.isActive()) {
            return Verdict.NONE;
        }
        return inspect(nested, owner);
    }

    private static Verdict inspectFade(AbstractFadeModifier fade, AbstractClientPlayer owner) {
        float alpha = fade instanceof PlayerAnimCrossfade crossfade
                ? crossfade.incomingAlpha(readInt(fade, FADE_TIME), 0.0F) : 1.0F;
        if (!Float.isFinite(alpha)) {
            alpha = 1.0F;
        }
        alpha = Math.max(0.0F, Math.min(1.0F, alpha));
        boolean sawPeach = false;
        if (alpha > 0.0F) {
            IAnimation incoming = fade.getAnim();
            if (incoming != null && incoming.isActive()) {
                Verdict verdict = inspect(incoming, owner);
                if (verdict == Verdict.FOREIGN) {
                    return Verdict.FOREIGN;
                }
                if (verdict == Verdict.PEACH) {
                    sawPeach = true;
                }
            }
        }
        if (alpha < 1.0F) {
            IAnimation outgoing = readAnimation(fade, FADE_BEGIN);
            if (outgoing != null && outgoing.isActive()) {
                Verdict verdict = inspect(outgoing, owner);
                if (verdict == Verdict.FOREIGN) {
                    return Verdict.FOREIGN;
                }
                if (verdict == Verdict.PEACH) {
                    sawPeach = true;
                }
            }
        }
        return sawPeach ? Verdict.PEACH : Verdict.NONE;
    }

    @SuppressWarnings("unchecked")
    private static List<IAnimation> layers(AnimationStack stack) {
        Object stored = read(stack, STACK_LAYERS);
        List<IAnimation> layers = new ArrayList<>();
        if (stored instanceof List<?> pairs) {
            for (Object pair : pairs) {
                if (pair instanceof Pair<?, ?> values && values.getRight() instanceof IAnimation animation) {
                    layers.add(animation);
                }
            }
        }
        return layers;
    }

    @SuppressWarnings("unchecked")
    private static List<AbstractModifier> modifiers(ModifierLayer<?> layer) {
        Object stored = read(layer, MODIFIERS);
        if (stored instanceof List<?> values) {
            List<AbstractModifier> modifiers = new ArrayList<>();
            for (Object value : values) {
                if (value instanceof AbstractModifier modifier) {
                    modifiers.add(modifier);
                }
            }
            return modifiers;
        }
        return List.of();
    }

    private static Object read(Object owner, Field field) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static int readInt(Object owner, Field field) {
        Object value = read(owner, field);
        return value instanceof Integer number ? number : 0;
    }

    private static IAnimation readAnimation(Object owner, Field field) {
        Object value = read(owner, field);
        return value instanceof IAnimation animation ? animation : null;
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private enum Verdict {
        NONE,
        PEACH,
        FOREIGN
    }
}
