package com.bslx.XueXiMod.shu.technique.release.chain;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastExpansion;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastMember;
import com.bslx.XueXiMod.shu.technique.release.multicast.MulticastParser;
import com.bslx.XueXiMod.shu.technique.release.sword.SwordLightProfile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 服务端唯一的五指拳心剑识别。
 * 只认同一个穷尽根上严格三飞锋加两凝锋的主组，贯穿必须已经有效绑定。
 */
public final class FiveFingerHeartRecognition {
    public static final int FLYING_COUNT = 3;
    public static final int CONDENSED_COUNT = 2;
    public static final int MEMBER_COUNT = FLYING_COUNT + CONDENSED_COUNT;
    public static final int STYLE = 1;

    private FiveFingerHeartRecognition() {
    }

    /** 两条释放路径都读这份结果。不符合时返回空，调用方继续走通用动作。 */
    public static Match match(List<Technique> techniques, ChainModifierPlan modifiers) {
        if (techniques == null || techniques.isEmpty() || modifiers == null) {
            return null;
        }
        int rootSlot = exhaustiveRoot(techniques);
        if (rootSlot < 0) {
            return null;
        }
        MulticastExpansion expansion = MulticastParser.parse(techniques, rootSlot);
        if (expansion == null || !expansion.applicable() || !expansion.releases()) {
            return null;
        }
        List<MulticastMember> hosts = primaryHosts(expansion);
        if (!strictSignature(techniques, hosts)) {
            return null;
        }
        if (extraAttackOutside(techniques, expansion, hosts)) {
            return null;
        }
        ChainModifierPlan.GroupBinding guided = guidedBinding(modifiers, rootSlot, hosts);
        ChainModifierPlan.GroupBinding sequential = sequentialBinding(modifiers, rootSlot, hosts);
        if (guided == null || sequential == null) {
            return null;
        }
        List<Integer> memberSlots = hostSlots(hosts);
        if (!covers(guided.memberSlots(), memberSlots) || !covers(sequential.memberSlots(), memberSlots)) {
            return null;
        }
        List<ChainModifierPlan.PiercingLink> links = effectiveLinks(modifiers, memberSlots);
        if (links.isEmpty()) {
            return null;
        }
        return new Match(rootSlot, memberSlots, links, prefixPiercing(links, rootSlot));
    }

    /** 这个宿主是否属于已识别主组。贯穿结算只看这一判据。 */
    public static boolean member(Match match, int hostSlot) {
        return match != null && match.memberSlots().contains(hostSlot);
    }

    private static int exhaustiveRoot(List<Technique> techniques) {
        int found = -1;
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            ReleaseDefinition definition = definitionOf(techniques.get(slotIndex));
            if (definition == null || definition.multicastSpec() == null
                    || definition.multicastSpec().kind() != com.bslx.XueXiMod.shu.technique.release.multicast.MulticastSpec.Kind.REMAINING) {
                continue;
            }
            if (found >= 0) {
                return -1;
            }
            found = slotIndex;
        }
        return found;
    }

    private static List<MulticastMember> primaryHosts(MulticastExpansion expansion) {
        List<MulticastMember> hosts = new ArrayList<>();
        for (MulticastMember member : expansion.orderedMembers()) {
            if (member != null && !member.independentEnchant()) {
                hosts.add(member);
            }
        }
        return hosts;
    }

    private static boolean strictSignature(List<Technique> techniques, List<MulticastMember> hosts) {
        if (hosts.size() != MEMBER_COUNT) {
            return false;
        }
        for (int ordinal = 0; ordinal < hosts.size(); ordinal++) {
            MulticastMember member = hosts.get(ordinal);
            if (!member.replicationIndexes().isEmpty() || member.ordinal() != ordinal) {
                return false;
            }
            Technique technique = techniqueAt(techniques, member.hostIndex());
            String expected = ordinal < FLYING_COUNT
                    ? SwordLightProfile.FLYING_EDGE_ID : SwordLightProfile.CONDENSED_EDGE_ID;
            if (technique == null || !expected.equals(technique.getId())) {
                return false;
            }
        }
        return true;
    }

    private static boolean extraAttackOutside(List<Technique> techniques, MulticastExpansion expansion,
                                               List<MulticastMember> hosts) {
        Set<Integer> consumed = new LinkedHashSet<>(expansion.consumedIndexes());
        Set<Integer> primary = new LinkedHashSet<>();
        for (MulticastMember member : hosts) {
            primary.add(member.hostIndex());
        }
        for (int slotIndex = 0; slotIndex < techniques.size(); slotIndex++) {
            if (consumed.contains(slotIndex) || primary.contains(slotIndex)) {
                continue;
            }
            ReleaseDefinition definition = definitionOf(techniques.get(slotIndex));
            if (definition != null && definition.role() == ChainRole.ATTACK) {
                return true;
            }
        }
        return false;
    }

    private static ChainModifierPlan.GroupBinding guidedBinding(ChainModifierPlan modifiers, int rootSlot,
                                                                 List<MulticastMember> hosts) {
        ChainModifierPlan.GroupBinding found = null;
        for (ChainModifierPlan.GroupBinding binding : modifiers.groupBindings()) {
            if (!binding.guided()) {
                continue;
            }
            if (binding.rootSlot() != rootSlot || !sameHosts(binding, hosts)) {
                return null;
            }
            if (found != null) {
                return null;
            }
            found = binding;
        }
        return found;
    }

    private static ChainModifierPlan.GroupBinding sequentialBinding(ChainModifierPlan modifiers, int rootSlot,
                                                                     List<MulticastMember> hosts) {
        ChainModifierPlan.GroupBinding found = null;
        for (ChainModifierPlan.GroupBinding binding : modifiers.groupBindings()) {
            if (!binding.sequential()) {
                continue;
            }
            if (binding.rootSlot() != rootSlot || !sameHosts(binding, hosts)) {
                return null;
            }
            if (found != null) {
                return null;
            }
            found = binding;
        }
        return found;
    }

    private static boolean sameHosts(ChainModifierPlan.GroupBinding binding, List<MulticastMember> hosts) {
        if (binding.memberSlots().size() != hosts.size()) {
            return false;
        }
        for (int ordinal = 0; ordinal < hosts.size(); ordinal++) {
            if (binding.memberSlots().get(ordinal) != hosts.get(ordinal).hostIndex()) {
                return false;
            }
        }
        return true;
    }

    private static List<ChainModifierPlan.PiercingLink> effectiveLinks(ChainModifierPlan modifiers,
                                                                        List<Integer> memberSlots) {
        List<ChainModifierPlan.PiercingLink> links = new ArrayList<>();
        Set<Integer> covered = new LinkedHashSet<>();
        for (ChainModifierPlan.PiercingLink link : modifiers.piercingLinks()) {
            if (!memberSlots.contains(link.hostSlot()) || link.modifierSlots().isEmpty()) {
                continue;
            }
            if (!covered.add(link.hostSlot())) {
                continue;
            }
            links.add(link);
        }
        return List.copyOf(links);
    }

    private static boolean prefixPiercing(List<ChainModifierPlan.PiercingLink> links, int rootSlot) {
        for (ChainModifierPlan.PiercingLink link : links) {
            for (int modifierSlot : link.modifierSlots()) {
                if (modifierSlot < rootSlot) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean covers(List<Integer> boundSlots, List<Integer> memberSlots) {
        return boundSlots.containsAll(memberSlots);
    }

    private static List<Integer> hostSlots(List<MulticastMember> hosts) {
        List<Integer> slots = new ArrayList<>();
        for (MulticastMember member : hosts) {
            slots.add(member.hostIndex());
        }
        return List.copyOf(slots);
    }

    private static Technique techniqueAt(List<Technique> techniques, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= techniques.size()) {
            return null;
        }
        return techniques.get(slotIndex);
    }

    private static ReleaseDefinition definitionOf(Technique technique) {
        return technique == null ? null : ReleaseRegistry.get(technique.getId());
    }

    /** 一次施法里唯一的五指拳心剑主组。 */
    public static final class Match {
        private final int rootSlot;
        private final List<Integer> memberSlots;
        private final List<ChainModifierPlan.PiercingLink> piercingLinks;
        private final boolean prefixPiercing;

        private Match(int rootSlot, List<Integer> memberSlots, List<ChainModifierPlan.PiercingLink> piercingLinks,
                      boolean prefixPiercing) {
            this.rootSlot = rootSlot;
            this.memberSlots = List.copyOf(memberSlots);
            this.piercingLinks = List.copyOf(piercingLinks);
            this.prefixPiercing = prefixPiercing;
        }

        public int rootSlot() {
            return rootSlot;
        }

        public List<Integer> memberSlots() {
            return memberSlots;
        }

        public List<ChainModifierPlan.PiercingLink> piercingLinks() {
            return piercingLinks;
        }

        /** 组前贯穿已经给五个可继承宿主绑定。 */
        public boolean prefixPiercing() {
            return prefixPiercing;
        }

        public boolean pierces(int hostSlot) {
            for (ChainModifierPlan.PiercingLink link : piercingLinks) {
                if (link.hostSlot() == hostSlot) {
                    return true;
                }
            }
            return false;
        }
    }
}
