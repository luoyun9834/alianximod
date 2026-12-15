package com.bslx.XueXiMod.client.action;

/**
 * 同一实体、当前动作和视角只选一路主骨。
 * Player Animator 已经写入这个模型时，旧主骨让位；原版视图没有这次写入时，仍由原采样画出来。
 */
public final class PoseWriteRoute {
    public enum Writer {
        PLAYER_ANIMATOR,
        VANILLA_VIEW,
        LEGACY
    }

    private PoseWriteRoute() {
    }

    public static Writer mainBones(
            boolean ownActionPlaying,
            boolean playerAnimatorWritesModel,
            boolean vanillaViewWithoutModel) {
        if (!ownActionPlaying) {
            return Writer.LEGACY;
        }
        if (vanillaViewWithoutModel || !playerAnimatorWritesModel) {
            return Writer.VANILLA_VIEW;
        }
        return Writer.PLAYER_ANIMATOR;
    }

    /** 新层已经写主骨时不再写第二遍。原版视图和未占有的旧动作仍要由原路径摆放。 */
    public static boolean placesLegacyMainBones(Writer writer) {
        return writer != Writer.PLAYER_ANIMATOR;
    }
}
