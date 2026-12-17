package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.network.CooldownSnapshot;
import com.bslx.XueXiMod.network.CastCooldownSyncPacket;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.skill.Skill;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 冷却显示的纯计算。不读客户端运行时，也不绘制。 */
public final class CastCooldownDisplay {
    public static final UUID ABSENT_STAFF = new UUID(0L, 0L);
    /** 与网络包解码上限共用，避免编码出解码会拒绝的快照。 */
    public static final int VISIBLE_CARRIER_LIMIT = CastCooldownSyncPacket.LIMIT_CARRIERS;

    private CastCooldownDisplay() {
    }

    public record Anchor(long gameTime, double clientTime, boolean present) {
    }

    public record Indicator(float coverage, boolean executing) {
        static final Indicator NONE = new Indicator(0f, false);
    }

    public static Indicator indicator(CooldownSnapshot.Carrier carrier, double now) {
        if (carrier == null) {
            return Indicator.NONE;
        }
        float coverage = carrierCoverage(carrier, now);
        return coverage == 0f && !carrier.executing() ? Indicator.NONE : new Indicator(coverage, carrier.executing());
    }

    /** 新快照只在服务端时间更晚时前跳。重复包沿用已经走过的时间，不把倒计时拨回起点。 */
    public static Anchor retarget(Anchor previous, long displayedTick, long incomingGameTime, double clientNow) {
        return retarget(previous, (double) displayedTick, incomingGameTime, clientNow);
    }

    /** 小数 tick 也要保留。重复快照沿用已经走过的时间，不把倒计时拨回起点。 */
    public static Anchor retarget(Anchor previous, double displayedTick, long incomingGameTime, double clientNow) {
        if (previous == null || !previous.present || incomingGameTime > displayedTick) {
            return new Anchor(incomingGameTime, clientNow, true);
        }
        return previous;
    }

    public static double shownTick(Anchor anchor, double clientNow) {
        if (anchor == null || !anchor.present) {
            return 0D;
        }
        double elapsed = clientNow - anchor.clientTime;
        if (Double.isNaN(elapsed) || elapsed <= 0D) {
            return anchor.gameTime;
        }
        double advanced = anchor.gameTime + elapsed;
        return Math.min(advanced, (double) Long.MAX_VALUE);
    }

    public static float coverage(CooldownSnapshot.Window window, double now) {
        if (window == null || now < window.startTick() || now >= window.readyTick()) {
            return 0f;
        }
        double duration = window.readyTick() - (double) window.startTick();
        if (duration <= 0L) {
            return 0f;
        }
        double remaining = window.readyTick() - now;
        if (remaining >= duration) {
            return 1f;
        }
        return (float) (remaining / duration);
    }

    public static float carrierCoverage(CooldownSnapshot.Carrier carrier, double now) {
        if (carrier == null) {
            return 0f;
        }
        CooldownSnapshot.Window blocked = carrier.allBlocked();
        if (coverage(blocked, now) > 0f) {
            return coverage(blocked, now);
        }
        return coverage(carrier.gap(), now);
    }

    public record Assembly(CooldownSnapshot.Carrier carrier, Map<String, CooldownSnapshot.Window> independent, double now) {
        static final Assembly EMPTY = new Assembly(null, Map.of(), 0D);

        static Assembly forPage(CooldownSnapshot snapshot, CooldownSnapshot.Carrier carrier,
                                boolean staff, boolean peach, double now) {
            if (carrier == null || carrier.staff() != staff || carrier.peach() != peach || carrier.independentSlots().isEmpty()) {
                return EMPTY;
            }
            return new Assembly(carrier, snapshot.independent(), now);
        }

        public float staffCell(StaffSkills.Entry entry) {
            if (carrier == null || !carrier.staff() || entry == null) {
                return 0f;
            }
            return cellCoverage(entry.assemblySlot, entry.techniqueId);
        }

        public float swordCell(Skill skill, int cellIndex) {
            if (carrier == null || carrier.staff() || carrier.peach() || skill == null
                    || cellIndex < 0 || cellIndex >= skill.getTechniques().size()) {
                return 0f;
            }
            Technique technique = skill.getTechniques().get(cellIndex);
            return technique == null ? 0f : cellCoverage(skill.assemblySlot(cellIndex), technique.getId());
        }

        public Set<Integer> originalSlots() {
            return carrier == null ? Set.of() : carrier.independentSlots().keySet();
        }

        public int gearIndex(int assemblySlot) {
            if (carrier == null || assemblySlot < 0 || !carrier.independentSlots().containsKey(assemblySlot)) {
                return -1;
            }
            if (carrier.staff() || carrier.peach()) {
                return assemblySlot;
            }
            return assemblySlot < Skill.CHAIN_LIMIT ? carrier.logicalSlot() * Skill.CHAIN_LIMIT + assemblySlot : -1;
        }

        public float gearCell(int assemblySlot, Technique technique) {
            return technique == null ? 0f : cellCoverage(assemblySlot, technique.getId());
        }

        float cellCoverage(int assemblySlot, String techniqueId) {
            if (carrier == null || techniqueId == null || !techniqueId.equals(carrier.independentSlots().get(assemblySlot))) {
                return 0f;
            }
            return coverage(independent.get(techniqueId), now);
        }
    }

    public static int coveredPixels(int size, float coverage) {
        if (size <= 0 || coverage <= 0f) {
            return 0;
        }
        return Math.max(1, Math.round(size * Math.min(1f, coverage)));
    }

    /** 白罩留在底边，上沿随着剩余比例向下退。 */
    public static int maskTop(int originY, int size, float coverage) {
        int covered = coveredPixels(size, coverage);
        if (covered <= 0) {
            return originY + Math.max(size, 0);
        }
        return originY + size - covered;
    }

    public static boolean claimOnce(Set<Integer> claimed, int identity) {
        return claimed != null && claimed.add(identity);
    }

    public static CooldownSnapshot.Carrier matchStaff(List<CooldownSnapshot.Carrier> carriers, UUID peeked, int inventorySlot) {
        UUID wanted = peeked == null ? ABSENT_STAFF : peeked;
        if (carriers == null) {
            return null;
        }
        for (CooldownSnapshot.Carrier carrier : carriers) {
            if (carrier.staff() && carrier.logicalSlot() == 0 && carrier.inventorySlot() == inventorySlot
                    && wanted.equals(carrier.staffId())) {
                return carrier;
            }
        }
        return null;
    }

    public static CooldownSnapshot.Carrier matchPeach(List<CooldownSnapshot.Carrier> carriers, int inventorySlot, int selectedSlot) {
        if (carriers == null || inventorySlot != selectedSlot) {
            return null;
        }
        for (CooldownSnapshot.Carrier carrier : carriers) {
            if (!carrier.staff() && carrier.peach() && carrier.logicalSlot() == 0
                    && carrier.inventorySlot() == inventorySlot) {
                return carrier;
            }
        }
        return null;
    }

    public static CooldownSnapshot.Carrier matchSword(List<CooldownSnapshot.Carrier> carriers, int inventorySlot,
                                                      int selectedSlot, int logicalSlot) {
        if (carriers == null || inventorySlot != selectedSlot || logicalSlot < 0 || logicalSlot > 3) {
            return null;
        }
        for (CooldownSnapshot.Carrier carrier : carriers) {
            if (carrier.staff() || carrier.peach()) {
                continue;
            }
            if (carrier.inventorySlot() == inventorySlot && carrier.logicalSlot() == logicalSlot) {
                return carrier;
            }
        }
        return null;
    }

    /** 伞走身份匹配；只有当前手持物确实是剑技载体时，才读取桃花链或普通四槽。 */
    public static CooldownSnapshot.Carrier heldChain(List<CooldownSnapshot.Carrier> carriers, boolean staff,
                                                     boolean swordCarrier, UUID peeked, int selectedSlot,
                                                     int logicalSlot) {
        if (staff) {
            return logicalSlot == 0 ? matchStaff(carriers, peeked, selectedSlot) : null;
        }
        if (!swordCarrier) {
            return null;
        }
        if (logicalSlot == 0) {
            CooldownSnapshot.Carrier peach = matchPeach(carriers, selectedSlot, selectedSlot);
            if (peach != null) {
                return peach;
            }
        }
        return matchSword(carriers, selectedSlot, selectedSlot, logicalSlot);
    }

    /** 快捷栏白罩只属于伞或服务端确认混合链的主手木剑。 */
    public static Indicator hotbarIndicator(List<CooldownSnapshot.Carrier> carriers, boolean staff, boolean woodenSword,
                                            UUID peeked, int inventorySlot, int selectedSlot, double now) {
        if (inventorySlot < 0 || inventorySlot > 8 || (!staff && !woodenSword)) {
            return Indicator.NONE;
        }
        CooldownSnapshot.Carrier carrier = staff
                ? matchStaff(carriers, peeked, inventorySlot)
                : matchPeach(carriers, inventorySlot, selectedSlot);
        return indicator(carrier, now);
    }

    /** 只有断线清缓存和传输序号。切维、克隆和重生都保留已经收到的新包。 */
    public static boolean clearsCache(String lifecycle) {
        return "logging_out".equals(lifecycle);
    }
}
