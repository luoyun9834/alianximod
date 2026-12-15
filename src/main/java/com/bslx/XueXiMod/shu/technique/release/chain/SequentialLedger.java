package com.bslx.XueXiMod.shu.technique.release.chain;

import java.util.UUID;

/**
 * 一组递势的序号账。
 * 序号在逻辑攻击首份实际发布时占用；命中和打空推进，修饰、失败和取消不推进。
 */
public final class SequentialLedger {
    private final UUID groupId;
    private final int rootSlot;
    private int nextSequence;
    private int occupiedSequence = -1;
    private int publishedSequence = -1;
    private float frozenContribution = Float.NaN;
    private int frozenHost = -1;
    private Object frozenAttack;
    private boolean publicationAdvanced;
    private boolean continuationArmed;
    private boolean closed;

    public SequentialLedger(UUID groupId, int rootSlot) {
        this.groupId = groupId == null ? new UUID(0L, 0L) : groupId;
        this.rootSlot = rootSlot;
    }

    public UUID groupId() {
        return groupId;
    }

    public int rootSlot() {
        return rootSlot;
    }

    public boolean closed() {
        return closed;
    }

    /** 组内接续结清后丢弃计数，下一组从头开始。 */
    public void close() {
        closed = true;
        occupiedSequence = -1;
        publishedSequence = -1;
        frozenContribution = Float.NaN;
        frozenHost = -1;
        frozenAttack = null;
        publicationAdvanced = false;
        continuationArmed = false;
    }

    /**
     * 同一逻辑攻击的首份实际发布时占用一次。
     * 父复制、子复制和错时后发份传入同一个攻击对象时继续复用。
     */
    public int occupyPublication(int hostSlot, Object attackIdentity) {
        if (closed) {
            return 0;
        }
        boolean sameAttack = attackIdentity != null && attackIdentity == frozenAttack;
        if (sameAttack && occupiedSequence >= 0) {
            return occupiedSequence;
        }
        if (occupiedSequence < 0 || frozenAttack == null || frozenHost != hostSlot) {
            int sequence = continuationArmed ? publishedSequence + 1 : nextSequence;
            occupiedSequence = sequence;
            frozenHost = hostSlot;
            frozenAttack = attackIdentity;
            frozenContribution = (float) ChainModifierPlan.sequentialBonus(sequence);
            publishedSequence = sequence;
            publicationAdvanced = false;
        }
        return occupiedSequence;
    }

    /** 同一逻辑攻击的复制份读取已经占用的贡献。 */
    public float freezeContribution(int hostSlot, float rawBaseDamage, Object attackIdentity) {
        if (closed) {
            return 0f;
        }
        occupyPublication(hostSlot, attackIdentity);
        return frozenContribution;
    }

    /** 逻辑攻击的首份已经成功发布。序号先留着，等复制结清后再推进。 */
    public void notePublication(int hostSlot, Object attackIdentity) {
        occupyPublication(hostSlot, attackIdentity);
    }

    /** 这一逻辑攻击的全部复制都结束后推进一次。失败和取消不调用。 */
    public void finishPublication(int hostSlot, Object attackIdentity) {
        if (closed || publicationAdvanced || occupiedSequence < 0 || frozenAttack != attackIdentity
                || frozenHost != hostSlot) {
            return;
        }
        nextSequence = occupiedSequence + 1;
        publicationAdvanced = true;
        continuationArmed = false;
        occupiedSequence = -1;
        publishedSequence = -1;
        frozenContribution = Float.NaN;
        frozenHost = -1;
        frozenAttack = null;
    }

    public float frozenContribution() {
        return Float.isFinite(frozenContribution) ? frozenContribution : 0f;
    }

    public int publishedSequence() {
        return publishedSequence;
    }

    /** 命中或打空后推进。失败、取消和纯修饰不调用这里。 */
    public void advanceAfterResolution() {
        if (closed || publishedSequence < 0) {
            return;
        }
        if (publicationAdvanced) {
            return;
        }
        nextSequence = publishedSequence + 1;
        occupiedSequence = -1;
        publishedSequence = -1;
        frozenContribution = Float.NaN;
        frozenHost = -1;
        frozenAttack = null;
        publicationAdvanced = true;
        continuationArmed = false;
    }

    /** 父段命中后，下一份实际子段取下一个序号。复制仍共用。 */
    public void armContinuation() {
        if (!closed && publishedSequence >= 0) {
            continuationArmed = true;
            occupiedSequence = -1;
            frozenHost = -1;
            frozenAttack = null;
            publicationAdvanced = false;
        }
    }

    /** 命中接续实际出手的子段取下一个序号。其复制份共用该序号。 */
    public int peekContinuationSequence() {
        if (closed) {
            return 0;
        }
        return publishedSequence >= 0 ? publishedSequence + 1 : nextSequence;
    }
}
