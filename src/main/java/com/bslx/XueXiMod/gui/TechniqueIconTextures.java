package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueIds;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import java.util.function.Predicate;

/**
 * 两处界面共用的术式图标选择。
 * 已注册编号先收成现行编号，有独立图就用独立图；缠枝和寄生种子显示改版图。
 * 未注册、表外和空值沿用分类图。绘制时只查这份对照，不探测文件；记住的是路径，资源重载后仍按原路径取图。
 * 物品端用谓词判断方块图集里的 sprite 是否可用，不另外查文件。
 */
public final class TechniqueIconTextures {
    private static final String VINE_MARK = "vine_mark";
    private static final String PARASITE_SEED = "parasite_seed";
    private static final String VINE_MARK_ART = "vine_mark_rose_balance";
    private static final String PARASITE_SEED_ART = "parasite_seed_rose_balance";
    private static final ResourceLocation UNKNOWN = texture("textures/gui/technique/other_none.png");

    private static final Set<String> FILE_STEMS = Set.of(
            "earth_break_ground",
            "fire_burn",
            "fire_burst",
            "fire_cool",
            "fire_detonate",
            "fire_fentian",
            "fire_flame_trail",
            "fire_heat_up",
            "fire_kindle",
            "fire_liaoli",
            "fire_liaoyuan",
            "fire_meteorite",
            "fire_nether_gloom",
            "fire_orb",
            "fire_pick_lamp",
            "fire_scorch_field",
            "fire_seed_sow",
            "fire_shock_ring",
            "fire_spark",
            "fire_upwell",
            "heat_beam",
            "keen_mark",
            "magic_arcane_missile",
            "magic_create_water",
            "magic_ignite",
            "metal_needle",
            "movement_dash",
            "movement_leap",
            "parasite_seed",
            "parasite_seed_rose_balance",
            "phantom_sword",
            "phantom_sword_surge",
            "rose_thorn_draw",
            "rose_thorn_whip",
            "rule_cast_anchor",
            "rule_double_cast",
            "rule_dual_release",
            "rule_exhaustive_release",
            "rule_gather_energy",
            "rule_guided_release",
            "rule_hit_continue",
            "rule_octuple_cast",
            "rule_octuple_release",
            "rule_quadruple_release",
            "rule_quintuple_cast",
            "rule_sequential_amplify",
            "rule_sixteen_release",
            "rule_stagger",
            "rule_surface_anchor",
            "rule_triple_cast",
            "rule_triple_release",
            "sinking_edge",
            "space_cut",
            "stone_hammer",
            "sword_array",
            "sword_come",
            "sword_condensed_edge",
            "sword_flight",
            "sword_flying_edge",
            "sword_guard",
            "sword_horizontal_slash",
            "sword_return_all",
            "sword_thrust",
            "sword_vertical_slash",
            "test_sustained",
            "tide_mark",
            "tide_sever",
            "trajectory_3d_interleave",
            "trajectory_drop",
            "trajectory_parallel",
            "trajectory_piercing",
            "trajectory_storm",
            "trajectory_tracking",
            "universal_lock_target",
            "vine_mark",
            "vine_mark_rose_balance",
            "water_blade",
            "water_bubble_column",
            "water_curtain",
            "water_deep_pressure",
            "water_disperse",
            "water_mist",
            "water_ring",
            "water_vortex",
            "water_wave",
            "water_weeping_arc",
            "water_yielding_ribbon"
    );

    private static final Map<String, ResourceLocation> INDIVIDUAL = individualLocations();
    private static final Map<String, ResourceLocation> CATEGORY = categoryLocations();

    private TechniqueIconTextures() {
    }

    public static ResourceLocation select(Technique technique) {
        return select(technique, location -> true);
    }

    public static ResourceLocation select(Technique technique, Predicate<ResourceLocation> available) {
        Predicate<ResourceLocation> usable = available == null ? location -> true : available;
        if (technique == null) {
            return availableOrUnknown(chosen(UNKNOWN, usable));
        }
        if (missing(technique.getId())) {
            return availableOrUnknown(category(technique.getType(), technique.getAttribute(), usable));
        }
        String canonicalId = TechniqueIds.canonicalId(technique.getId());
        if (missing(canonicalId) || TechniqueManager.getById(canonicalId) == null) {
            return availableOrUnknown(category(technique.getType(), technique.getAttribute(), usable));
        }
        ResourceLocation individual = INDIVIDUAL.get(displayStem(canonicalId));
        if (individual != null && usable.test(individual)) {
            return individual;
        }
        ResourceLocation fallback = category(technique.getType(), technique.getAttribute(), usable);
        return availableOrUnknown(fallback);
    }

    private static String displayStem(String canonicalId) {
        if (VINE_MARK.equals(canonicalId)) {
            return VINE_MARK_ART;
        }
        if (PARASITE_SEED.equals(canonicalId)) {
            return PARASITE_SEED_ART;
        }
        return canonicalId;
    }

    private static ResourceLocation category(TechniqueType type, ShuAttribute attribute,
                                              Predicate<ResourceLocation> available) {
        String kind = type == TechniqueType.SWORD ? "attack" : "other";
        String attributeId = attribute == null ? null : attribute.getId();
        if (missing(attributeId)) {
            attributeId = "none";
        }
        ResourceLocation typed = chosen(CATEGORY.get(kind + "_" + attributeId), available);
        if (typed != null) {
            return typed;
        }
        ResourceLocation untyped = chosen(CATEGORY.get(kind + "_none"), available);
        if (untyped != null) {
            return untyped;
        }
        return chosen(UNKNOWN, available);
    }

    private static ResourceLocation chosen(ResourceLocation location, Predicate<ResourceLocation> available) {
        if (location != null && available.test(location)) {
            return location;
        }
        return null;
    }

    private static ResourceLocation availableOrUnknown(ResourceLocation location) {
        return location == null ? UNKNOWN : location;
    }

    private static boolean missing(String value) {
        return value == null || value.isBlank();
    }

    private static Map<String, ResourceLocation> individualLocations() {
        Map<String, ResourceLocation> locations = new HashMap<>();
        for (String stem : FILE_STEMS) {
            locations.put(stem, texture("textures/gui/technique/individual/" + stem + ".png"));
        }
        return Map.copyOf(locations);
    }

    private static Map<String, ResourceLocation> categoryLocations() {
        Map<String, ResourceLocation> locations = new HashMap<>();
        String[] kinds = {"attack", "other"};
        String[] attributeIds = {"none", "wood", "fire", "water", "earth", "metal"};
        for (String kind : kinds) {
            for (String attributeId : attributeIds) {
                String key = kind + "_" + attributeId;
                locations.put(key, texture("textures/gui/technique/" + key + ".png"));
            }
        }
        return Map.copyOf(locations);
    }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, path);
    }
}
