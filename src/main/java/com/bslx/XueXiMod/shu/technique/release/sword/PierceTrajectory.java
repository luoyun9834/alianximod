package com.bslx.XueXiMod.shu.technique.release.sword;

/**
 * 一条剑光轨迹的不可变标识。
 * 父份、子份和实体份都保留，同一逻辑攻击里的每一份因此各自取额度。
 */
public record PierceTrajectory(int hostSlot, int parentCopy, int childCopy, int entityCopy) {
    public PierceTrajectory {
        hostSlot = Math.max(0, hostSlot);
        parentCopy = Math.max(0, parentCopy);
        childCopy = Math.max(0, childCopy);
        entityCopy = Math.max(0, entityCopy);
    }

    /** 主机没有保存原始格时的压缩下标。不合法下标归到第一格。 */
    public static PierceTrajectory packed(int hostSlot, int copyIndex) {
        return new PierceTrajectory(hostSlot, copyIndex, 0, 0);
    }

    /** 三段轨迹合成一个稳定键。各段独立，不按外层复制号合并。 */
    public String quotaKey() {
        return hostSlot + ":" + parentCopy + ":" + childCopy + ":" + entityCopy;
    }
}
