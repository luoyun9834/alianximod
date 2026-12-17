package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.player.LearningGraph;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;

import java.util.List;

/** 八项被动领悟。当前是否生效只看学习点，不看装配槽。 */
public final class WorldInsights {
    public static final int POINT_LIMIT = 3;

    public enum Insight {
        WATER_GUIDE("water_guide", "引流", LearningGraph.Stage.MORTAL, ShuAttribute.WATER),
        WATER_RESIDUE("water_residue", "余泽", LearningGraph.Stage.MYSTIC, ShuAttribute.WATER),
        WATER_BORROW("water_borrow", "借势", LearningGraph.Stage.MYSTIC, ShuAttribute.WATER),
        FIRE_SCORCH("fire_scorch_field", "灼地", LearningGraph.Stage.MYSTIC, ShuAttribute.FIRE),
        WOOD_ATTACH("wood_attach", "附生", LearningGraph.Stage.MYSTIC, ShuAttribute.WOOD),
        EARTH_RIDGE("earth_ridge", "起垄", LearningGraph.Stage.MORTAL, ShuAttribute.EARTH),
        EARTH_COMPACT("earth_compact", "夯土", LearningGraph.Stage.MYSTIC, ShuAttribute.EARTH),
        METAL_PRESERVE("metal_preserve", "护脉", LearningGraph.Stage.MYSTIC, ShuAttribute.METAL);

        private final String id;
        private final String name;
        private final LearningGraph.Stage stage;
        private final ShuAttribute attribute;

        Insight(String id, String name, LearningGraph.Stage stage, ShuAttribute attribute) {
            this.id = id;
            this.name = name;
            this.stage = stage;
            this.attribute = attribute;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return name;
        }

        public LearningGraph.Stage stage() {
            return stage;
        }

        public ShuAttribute attribute() {
            return attribute;
        }

        public String nameKey() {
            return "gui.xueximod.insight." + id + ".name";
        }

        public Component nameText() {
            return Component.translatableWithFallback(nameKey(), name);
        }
    }

    public record Offer(
            String id,
            String name,
            LearningGraph.Stage stage,
            ShuAttribute attribute,
            boolean comprehended,
            boolean active,
            boolean stageOpen,
            boolean canLearn,
            boolean canToggle,
            int points,
            int pointLimit) {
    }

    private WorldInsights() {
    }

    public static boolean active(ServerPlayer player, String id) {
        return player != null && enabled(PlayerShuData.get(player), id);
    }

    public static boolean enabled(PlayerShuData data, String id) {
        return known(id) && data != null && data.insightActive(id);
    }

    public static Insight insight(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        for (Insight insight : Insight.values()) {
            if (insight.id.equals(id)) {
                return insight;
            }
        }
        return null;
    }

    public static boolean known(String id) {
        return insight(id) != null;
    }

    public static int points(PlayerShuData data) {
        if (data == null) {
            return 0;
        }
        return Math.min(POINT_LIMIT, Integer.bitCount(stageMask(data)));
    }

    public static int occupied(PlayerShuData data) {
        if (data == null) {
            return 0;
        }
        int occupied = 0;
        for (Insight insight : Insight.values()) {
            if (data.insightActive(insight.id)) {
                occupied++;
            }
        }
        return occupied;
    }

    public static boolean stageReached(PlayerShuData data, LearningGraph.Stage stage) {
        if (data == null || stage == null) {
            return false;
        }
        if (stage == LearningGraph.Stage.MORTAL) {
            return true;
        }
        return (stageMask(data) & (1 << stage.ordinal())) != 0;
    }

    public static boolean canLearn(PlayerShuData data, String id) {
        Insight insight = insight(id);
        return insight != null
                && data != null
                && !data.hasInsight(id)
                && stageReached(data, insight.stage)
                && occupied(data) < points(data);
    }

    public static boolean canResume(PlayerShuData data, String id) {
        return insight(id) != null
                && data != null
                && data.hasInsight(id)
                && !data.insightActive(id)
                && occupied(data) < points(data);
    }

    public static List<Offer> offers(PlayerShuData data) {
        int mask = stageMask(data);
        int available = data == null ? 0 : Math.min(POINT_LIMIT, Integer.bitCount(mask));
        int used = occupied(data);
        Insight[] values = Insight.values();
        Offer[] offers = new Offer[values.length];
        for (int index = 0; index < values.length; index++) {
            Insight insight = values[index];
            boolean comprehended = data != null && data.hasInsight(insight.id);
            boolean enabled = data != null && data.insightActive(insight.id);
            boolean stageOpen = (mask & (1 << insight.stage.ordinal())) != 0;
            offers[index] = new Offer(
                    insight.id,
                    insight.displayName(),
                    insight.stage,
                    insight.attribute,
                    comprehended,
                    enabled,
                    stageOpen,
                    !comprehended && stageOpen && used < available,
                    comprehended && !enabled && used < available,
                    available,
                    POINT_LIMIT);
        }
        return List.of(offers);
    }

    public static Component messageUnavailable() {
        return text("message.xueximod.insight.unavailable", "现在不能调整这项领悟");
    }

    public static Component messagePoints() {
        return text("message.xueximod.insight.points", "领悟点已经用完");
    }

    public static Component messageLearned(Insight insight) {
        return text("message.xueximod.insight.learned", "已领悟「%s」", insight.nameText());
    }

    public static Component messageResumed(Insight insight) {
        return text("message.xueximod.insight.resumed", "「%s」已经生效", insight.nameText());
    }

    public static Component messageRested(Insight insight) {
        return text("message.xueximod.insight.rested", "「%s」已经换下，参悟记录仍在", insight.nameText());
    }

    public static Component titleText() {
        return text("gui.xueximod.insight.title", "被动领悟");
    }

    public static Component pointsText(int used, int current, int limit) {
        return text("gui.xueximod.insight.points", "占用 %s / 当前 %s，上限 %s", used, current, limit);
    }

    public static Component hintText() {
        return text("gui.xueximod.insight.hint", "首次学习消耗对应原胚和研习简，重选免费");
    }

    public static Component learnText() {
        return text("gui.xueximod.insight.learn", "学习");
    }

    public static Component activateText() {
        return text("gui.xueximod.insight.activate", "生效");
    }

    public static Component restText() {
        return text("gui.xueximod.insight.rest", "换下");
    }

    public static Component backText() {
        return text("gui.xueximod.insight.back", "返回");
    }

    public static Component activeText() {
        return text("gui.xueximod.insight.active", "生效中");
    }

    public static Component historyText() {
        return text("gui.xueximod.insight.history", "已参悟，可重选");
    }

    public static Component readyText() {
        return text("gui.xueximod.insight.ready", "可以学习");
    }

    public static Component stageLockedText() {
        return text("gui.xueximod.insight.stage_locked", "阶段未到");
    }

    public static Component pointLockedText() {
        return text("gui.xueximod.insight.point_locked", "领悟点不足");
    }

    public static Component stageText(LearningGraph.Stage stage) {
        return switch (stage) {
            case MORTAL -> text("gui.xueximod.daozhang.stage.mortal", "凡胎");
            case MYSTIC -> text("gui.xueximod.daozhang.stage.mystic", "通玄");
            case TRANSCENDENT -> text("gui.xueximod.daozhang.stage.transcendent", "化境");
        };
    }

    public static Component attributeText(ShuAttribute attribute) {
        ShuAttribute resolved = attribute == null ? ShuAttribute.NONE : attribute;
        String fallback = switch (resolved) {
            case NONE -> "无";
            case WOOD -> "木";
            case FIRE -> "火";
            case WATER -> "水";
            case EARTH -> "土";
            case METAL -> "金";
        };
        return text(resolved.getTranslationKey(), fallback);
    }

    public static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(key, fallback, args);
    }

    private static int stageMask(PlayerShuData data) {
        if (data == null) {
            return 0;
        }
        int mask = 1 << LearningGraph.Stage.MORTAL.ordinal();
        int higher = (1 << LearningGraph.Stage.MYSTIC.ordinal())
                | (1 << LearningGraph.Stage.TRANSCENDENT.ordinal());
        for (String techniqueId : data.getLearnedTechniqueIds()) {
            if ((mask & higher) == higher) {
                break;
            }
            if (known(techniqueId) || !playerActive(techniqueId)) {
                continue;
            }
            LearningGraph.Node node = LearningGraph.node(techniqueId);
            if (node == null || node.stage() == null || node.stage() == LearningGraph.Stage.MORTAL) {
                continue;
            }
            mask |= 1 << node.stage().ordinal();
        }
        return mask;
    }

    private static boolean playerActive(String techniqueId) {
        Technique technique = TechniqueManager.getById(techniqueId);
        return technique != null && TechniqueAccess.allowsPlayerUse(technique);
    }
}
