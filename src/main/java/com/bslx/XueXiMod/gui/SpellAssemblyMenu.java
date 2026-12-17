package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.item.SkillStoneItem;
import com.bslx.XueXiMod.item.StaffData;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.network.BoundSkillSyncPacket;
import com.bslx.XueXiMod.network.ChainAdmission;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.player.PlayerSpellStorage;
import com.bslx.XueXiMod.status.wood.peach.PeachMixedChain;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.SkillStoneData;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.SwordMulticastGate;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCarrierGate;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureTexts;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierCheck;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierDecision;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureReactions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 玩家打开装配界面时的菜单。负责术式收纳、伞槽或四条剑技槽的摆放、过滤和写回。
 * 剑技每条 {@link Skill#CHAIN_LIMIT} 格，四条共 48 格。伞槽和灼灼混合链不使用这个上限。
 * 不负责释放、命中或扣魔力。
 */
public class SpellAssemblyMenu extends AbstractContainerMenu {
    public static final int STORAGE = PlayerSpellStorage.SIZE;
    public static final int GUI_W = 512;
    public static final int GUI_H = 276;
    public static final int PITCH = 18;
    public static final int ROW = 29;
    public static final int SPELL_COLUMNS = 8;
    public static final int SWORD_X = 76;
    public static final int SWORD_Y = 79;
    public static final int SPELL_X = 30;
    public static final int SPELL_Y = 80;
    public static final int STORAGE_X = 331;
    public static final int STORAGE_Y = 101;
    public static final int DRAWER_X = 322;
    public static final int DRAWER_Y = 166;
    public static final int INV_X = DRAWER_X + 9;
    public static final int INV_Y = DRAWER_Y + 15;
    public static final int HOTBAR_Y = DRAWER_Y + 73;
    private final SimpleContainer storage;
    private final SimpleContainer gear;
    private final Player player;
    private final boolean staff;
    private final int gearSlots;
    private final int boundHotbar;
    private final ItemStack boundStaff;
    private final boolean[] preservedChain = new boolean[4];
    private final boolean[] retrievalFrozen = new boolean[4];
    private boolean peachRetrievalFrozen;
    private boolean staffRetrievalFrozen;
    private boolean staffLocked;
    private boolean peachMixed;
    private boolean suppress;
    private TechniqueType typeFilter;
    private ShuAttribute attrFilter;

    /** 服务端载入收纳并按主手伞或已绑定剑技填槽；客户端只排槽位。 */
    public SpellAssemblyMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, null);
    }

    /** 客户端用打开包里的混合标记排同样的槽，不能在本地重新判断服务端花谱。 */
    public SpellAssemblyMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buffer) {
        super(ModMenuTypes.SPELL_ASSEMBLY.get(), containerId);
        this.player = playerInventory.player;
        this.staff = StaffItem.holds(player.getMainHandItem());
        boolean serverMixed = player instanceof ServerPlayer serverPlayer
                && PeachZhuozhuoState.readsMixedChain(serverPlayer);
        boolean clientMixed = buffer != null && buffer.readableBytes() > 0 && buffer.readBoolean();
        this.peachMixed = !this.staff && (buffer != null ? clientMixed : serverMixed);
        this.boundHotbar = player.getInventory().selected;
        this.boundStaff = this.staff ? player.getMainHandItem() : ItemStack.EMPTY;
        int rawSlots = staff ? ((StaffItem) boundStaff.getItem()).data().slotCount()
                : peachMixed ? PeachMixedChain.SLOTS : Skill.CHAIN_LIMIT * 4;
        this.gearSlots = staff ? Math.max(1, Math.min(StaffData.SLOT_CAP, rawSlots)) : rawSlots;
        this.storage = new SimpleContainer(STORAGE);
        this.gear = new SimpleContainer(gearSlots);
        if (player instanceof ServerPlayer) {
            SimpleContainer loaded = PlayerSpellStorage.load(player);
            PlayerSpellStorage.migrate(player, loaded);
            for (int storageIndex = 0; storageIndex < STORAGE; storageIndex++) {
                storage.setItem(storageIndex, loaded.getItem(storageIndex));
            }
            PlayerSpellStorage.save(player, storage);
            fillGear();
        }
        for (int index = 0; index < PlayerSpellStorage.SIZE; index++) {
            int col = index % 9;
            int row = index / 9;
            addSlot(new StorageSlot(storage, index, STORAGE_X + col * PITCH, STORAGE_Y + row * PITCH));
        }
        for (int index = 0; index < gearSlots; index++) {
            addSlot(new GearSlot(index, gearX(index), gearY(index)));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INV_X + col * PITCH, INV_Y + row * PITCH));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INV_X + col * PITCH, HOTBAR_Y));
        }
    }

    /** 剑术页用十二条通用格；术法页和混合链仍按八列。 */
    public int gridColumns() {
        return swordChains() ? Skill.CHAIN_LIMIT : SPELL_COLUMNS;
    }

    public boolean swordChains() {
        return !staff && !peachMixed;
    }

    /** 超过段数上限的旧链保留原数据，对应行的格子保持空白且不可改。 */
    public boolean chainPreserved(int chain) {
        return chain >= 0 && chain < preservedChain.length && preservedChain[chain];
    }

    private int gearX(int index) {
        int column = index % gridColumns();
        return (swordChains() ? SWORD_X : SPELL_X) + column * PITCH;
    }

    private int gearY(int index) {
        int row = index / gridColumns();
        return (swordChains() ? SWORD_Y : SPELL_Y) + row * ROW;
    }

    /** 空槽始终显示。有筛选时，术式石的类型和属性都要对上。 */
    public boolean matchesFilter(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        SkillStoneData data = SkillStoneItem.getData(stack);
        if (data == null || data.getTechnique() == null) {
            return typeFilter == null && attrFilter == null;
        }
        Technique technique = data.getTechnique();
        if (typeFilter != null && technique.getType() != typeFilter) {
            return false;
        }
        return attrFilter == null || technique.getAttribute() == attrFilter;
    }

    /** 记下当前类型和属性筛选。空值表示这一项不限。 */
    public void setFilters(TechniqueType type, ShuAttribute attribute) {
        this.typeFilter = type;
        this.attrFilter = attribute;
    }

    public TechniqueType currentType() {
        return typeFilter;
    }

    public ShuAttribute currentAttribute() {
        return attrFilter;
    }

    public boolean staff() {
        return staff;
    }

    public boolean peachMixed() {
        return peachMixed;
    }

    public int gearRows() {
        int columns = gridColumns();
        return Math.max(1, (gearSlots + columns - 1) / columns);
    }

    public int gearSlotCount() {
        return gearSlots;
    }

    public int panelWidth() {
        return GUI_W;
    }

    public int panelHeight() {
        return GUI_H;
    }

    public boolean staffLocked() {
        return staffLocked;
    }

    /** 收纳、装配槽和背包之间快速移动。正在装配的那把伞不能被移走。 */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (staff && index == boundMenuSlot()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        int gearStart = STORAGE;
        int gearEnd = STORAGE + gearSlots;
        if (index < STORAGE) {
            if (!moveItemStackTo(stack, gearEnd, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (index < gearEnd) {
            if (!moveItemStackTo(stack, 0, STORAGE, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, gearEnd, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return result;
    }

    /** 主手仍可释放，且打开时的那把伞还在原快捷栏并保持槽数，界面才继续有效。 */
    @Override
    public boolean stillValid(Player player) {
        if (peachMixed) {
            return player instanceof ServerPlayer serverPlayer
                    && serverPlayer.isAlive()
                    && PeachZhuozhuoState.readsMixedChain(serverPlayer);
        }
        return player.isAlive()
                && SkillCarrier.canRelease(player.getItemInHand(InteractionHand.MAIN_HAND))
                && boundStaffIntact();
    }

    /** 拦住更换这把伞，以及溢出锁定或超长剑技链的装配槽。 */
    @Override
    public void clicked(int slotIndex, int button, ClickType clickType, Player clickingPlayer) {
        if (staff && touchesBoundStaff(slotIndex, button, clickType)) {
            if (clickingPlayer instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.literal("装配时不能更换这把伞"), true);
                serverPlayer.closeContainer();
            }
            return;
        }
        if (staff && !boundStaffIntact()) {
            if (clickingPlayer instanceof ServerPlayer serverPlayer) {
                serverPlayer.closeContainer();
            }
            return;
        }
        if (staffLocked && slotIndex >= 0 && slotIndex < this.slots.size() && this.slots.get(slotIndex) instanceof GearSlot) {
            if (clickingPlayer instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("gui.xueximod.staff.overflow_edit"), true);
            }
            return;
        }
        if (slotIndex >= 0 && slotIndex < this.slots.size() && this.slots.get(slotIndex) instanceof GearSlot gearSlot && gearSlot.preserved()) {
            if (clickingPlayer instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.literal("这条剑技超过 " + Skill.CHAIN_LIMIT + " 段，未改动原数据"), true);
            }
            return;
        }
        if (clickingPlayer instanceof ServerPlayer serverPlayer && clickType == ClickType.PICKUP
                && slotIndex >= 0 && slotIndex < this.slots.size()) {
            String refusal = capturePlacementRefusal(this.slots.get(slotIndex), getCarried());
            if (refusal != null) {
                announcePlacementRefusal(serverPlayer, refusal);
                return;
            }
        }
        super.clicked(slotIndex, button, clickType, clickingPlayer);
    }

    String capturePlacementRefusal(Slot slot, ItemStack carried) {
        if (!staff || staffLocked || !(slot instanceof GearSlot gearSlot) || carried.isEmpty()) {
            return null;
        }
        if (!StaffSkills.captureEdit(boundStaff)) {
            SkillStoneData data = SkillStoneItem.getData(carried);
            if (data == null || data.getTechnique() == null
                    || !StaffSkills.captureEdit(List.of(new StaffSkills.Entry(
                            data.getSpellId(), data.getEmbryoAttribute())))) {
                return null;
            }
        }
        return rejectReason(carried, gearSlot.gearIndex);
    }

    CapturePreview capturePreview(Slot slot, SkillStoneData data, int configuredCooldown) {
        if (!staff || !(slot instanceof GearSlot)) {
            return null;
        }
        List<StaffSkills.Entry> candidate = candidateReplacing(ItemStack.EMPTY, -1);
        if (!StaffSkills.captureEdit(candidate)) {
            return null;
        }
        Skill skill = StaffSkills.skillFromEntries(candidate);
        CaptureCarrierCheck checked = ActorCaptureCarrierGate.inspect(skill, true, true);
        Technique technique = data.getTechnique();
        if (checked.decision() == CaptureCarrierDecision.DRAFT) {
            ElementReaction reaction = ElementReaction.of(data.getEmbryoAttribute(), technique.getAttribute());
            return new CapturePreview(1.0F, CaptureReactions.scaleCooldown(configuredCooldown, reaction));
        }
        if (checked.decision() != CaptureCarrierDecision.READY || checked.plan() == null) {
            return null;
        }
        CaptureReactions reactions = CaptureReactions.resolve(skill, checked.plan());
        if (checked.plan().payloadTechniqueId().equals(technique.getId())) {
            Technique host = skill.getTechniques().get(checked.plan().captureOriginalIndex());
            return new CapturePreview(reactions.payloadDamageMultiplier(host), reactions.payloadCooldown(configuredCooldown));
        }
        return new CapturePreview(1.0F, reactions.hostCooldown(configuredCooldown));
    }

    record CapturePreview(float damageMultiplier, int cooldownTicks) {
    }

    /** 关闭时只保存术式收纳。装配槽在每次放入或取出时已经写回。 */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer) {
            PlayerSpellStorage.save(player, storage);
        }
    }

    /** 把伞条目或四条剑技填进装配槽。溢出的伞和超过段数上限的剑技只保留原数据。 */
    private void fillGear() {
        suppress = true;
        for (int gearIndex = 0; gearIndex < gearSlots; gearIndex++) {
            gear.setItem(gearIndex, ItemStack.EMPTY);
        }
        if (staff) {
            if (StaffSkills.overflowHeld(boundStaff)) {
                staffLocked = true;
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(Component.translatable("gui.xueximod.staff.overflow_edit"), true);
                }
                return;
            }
            if (StaffSkills.holdsRetired(boundStaff)) {
                fillRetiredStaff();
            } else if (!placeStaff(StaffSkills.slottedEntries(boundStaff))) {
                for (int gearIndex = 0; gearIndex < gearSlots; gearIndex++) {
                    gear.setItem(gearIndex, ItemStack.EMPTY);
                }
                staffRetrievalFrozen = true;
            }
        } else if (player instanceof ServerPlayer serverPlayer) {
            if (peachMixed) {
                fillPeach(serverPlayer);
            } else for (int slot = 0; slot < 4; slot++) {
                CompoundTag raw = rawBoundSkill(serverPlayer, slot);
                if (raw == null) {
                    continue;
                }
                ListTag techniques = raw.getList("Techniques", net.minecraft.nbt.Tag.TAG_COMPOUND);
                if (techniques.size() > Skill.CHAIN_LIMIT) {
                    preservedChain[slot] = true;
                    continue;
                }
                RetiredAssembly.Retrieval retrieval = swordRetrieval(raw);
                if (retrieval == null) {
                    clearChain(slot);
                    retrievalFrozen[slot] = true;
                    continue;
                }
                boolean retiredVisible = false;
                boolean collision = false;
                for (int sourceSlot = 0; sourceSlot < Skill.CHAIN_LIMIT; sourceSlot++) {
                    int source = retrieval.source(sourceSlot);
                    if (source < 0) {
                        continue;
                    }
                    CompoundTag entry = retrieval.stored().getCompound(source);
                    Technique listed = TechniqueManager.getById(entry.getString("Id"));
                    boolean retired = RetiredAssembly.retired(listed);
                    if (listed == null || (!retired && !TechniqueAccess.allowsPlayerUse(listed))) {
                        collision = true;
                        break;
                    }
                    if (!gear.getItem(slot * Skill.CHAIN_LIMIT + sourceSlot).isEmpty()) {
                        collision = true;
                        break;
                    }
                    gear.setItem(slot * Skill.CHAIN_LIMIT + sourceSlot,
                            stone(listed.getId(), ShuAttribute.fromId(entry.getString("Embryo"))));
                    retiredVisible |= retired;
                }
                if (collision || (retiredVisible && !safeSwordRetrieval(serverPlayer, slot))) {
                    clearChain(slot);
                    retrievalFrozen[slot] = true;
                } else if (retiredVisible) {
                    retrievalFrozen[slot] = true;
                }
            }
        }
        suppress = false;
    }

    private void fillPeach(ServerPlayer serverPlayer) {
        CompoundTag root = serverPlayer.getPersistentData().getCompound("xueximod_peach_mixed_chain");
        if (PeachMixedChain.storedRetired(root) && PeachMixedChain.retrieval(root) == null) {
            peachRetrievalFrozen = true;
            return;
        }
        Skill skill = PeachMixedChain.visible(root);
        if (skill == null) {
            return;
        }
        boolean retiredVisible = false;
        List<Technique> techniques = skill.getTechniques();
        List<ShuAttribute> embryos = skill.getEmbryos();
        for (int index = 0; index < techniques.size() && index < PeachMixedChain.SLOTS; index++) {
            int slot = skill.assemblySlot(index);
            if (slot < 0 || slot >= PeachMixedChain.SLOTS) {
                slot = index;
            }
            if (!gear.getItem(slot).isEmpty()) {
                clearPeach();
                peachRetrievalFrozen = true;
                return;
            }
            ShuAttribute embryo = index < embryos.size() ? embryos.get(index) : ShuAttribute.NONE;
            gear.setItem(slot, stone(techniques.get(index).getId(), embryo));
            retiredVisible |= RetiredAssembly.retired(techniques.get(index));
        }
        if (retiredVisible) {
            peachRetrievalFrozen = true;
        }
        if (retiredVisible && PeachMixedChain.retrieval(root) == null) {
            clearPeach();
            peachRetrievalFrozen = true;
        }
    }

    private void clearChain(int chain) {
        for (int slotIndex = 0; slotIndex < Skill.CHAIN_LIMIT; slotIndex++) {
            gear.setItem(chain * Skill.CHAIN_LIMIT + slotIndex, ItemStack.EMPTY);
        }
    }

    private void clearPeach() {
        for (int slot = 0; slot < PeachMixedChain.SLOTS; slot++) {
            gear.setItem(slot, ItemStack.EMPTY);
        }
    }

    /** 退役石按原始格显示。槽位重复或越界时不显示，也不允许改写。 */
    private void fillRetiredStaff() {
        List<StaffSkills.Entry> entries = StaffSkills.slottedEntries(boundStaff);
        boolean unsafe = false;
        for (StaffSkills.Entry entry : entries) {
            Technique listed = TechniqueManager.getById(entry.techniqueId);
            boolean retired = RetiredAssembly.retired(listed);
            if (listed == null || (!retired && !TechniqueAccess.allowsPlayerUse(listed))) {
                continue;
            }
            int sourceSlot = entry.assemblySlot;
            if (sourceSlot < 0 || sourceSlot >= gearSlots || !gear.getItem(sourceSlot).isEmpty()) {
                unsafe = true;
                break;
            }
            gear.setItem(sourceSlot, stone(entry.techniqueId, entry.embryo));
        }
        if (unsafe) {
            for (int gearIndex = 0; gearIndex < gearSlots; gearIndex++) {
                gear.setItem(gearIndex, ItemStack.EMPTY);
            }
        }
        staffRetrievalFrozen = true;
    }

    /** 按保存的装配格放上。重复或越界时返回失败，调用方清空并冻结写入。 */
    private boolean placeStaff(List<StaffSkills.Entry> entries) {
        for (StaffSkills.Entry entry : entries) {
            int sourceSlot = entry.assemblySlot;
            ItemStack icon = stone(entry.techniqueId, entry.embryo);
            if (sourceSlot < 0 || sourceSlot >= gearSlots || icon.isEmpty() || !gear.getItem(sourceSlot).isEmpty()) {
                return false;
            }
            gear.setItem(sourceSlot, icon);
        }
        return true;
    }

    private boolean safeSwordRetrieval(ServerPlayer serverPlayer, int chain) {
        CompoundTag stored = rawBoundSkill(serverPlayer, chain);
        return stored != null && swordRetrieval(stored) != null && visibleMatchesStored(stored, visibleStones(chain));
    }

    private static boolean visibleMatchesStored(CompoundTag stored, List<RetiredAssembly.Stone> visible) {
        RetiredAssembly.Retrieval retrieval = swordRetrieval(stored);
        if (retrieval == null || visible == null) {
            return false;
        }
        Set<Integer> seen = new java.util.HashSet<>();
        for (int slot = 0; slot < visible.size(); slot++) {
            RetiredAssembly.Stone stone = visible.get(slot);
            if (stone == null) {
                continue;
            }
            int source = retrieval.source(slot);
            if (source < 0 || !seen.add(source)) {
                return false;
            }
            CompoundTag entry = retrieval.stored().getCompound(source);
            if (!stone.id().equals(entry.getString("Id"))
                    || stone.embryo() != ShuAttribute.fromId(entry.getString("Embryo"))) {
                return false;
            }
        }
        return seen.size() == retrieval.sources().size();
    }

    /** 先备好整份候选。伞一次替换；剑技四条都通过后才写入。跳过术法和被保留的长链。 */
    private boolean writeGear() {
        if (!(player instanceof ServerPlayer serverPlayer) || suppress) {
            return true;
        }
        if (staff) {
            if (staffLocked || StaffSkills.overflowHeld(boundStaff)) {
                return true;
            }
            if (!boundStaffIntact()) {
                serverPlayer.closeContainer();
                return true;
            }
            if (staffRetrievalFrozen || StaffSkills.holdsRetired(boundStaff)) {
                serverPlayer.displayClientMessage(Component.translatable(RetiredAssembly.RETRIEVE_FIRST), true);
                return false;
            }
            List<StaffSkills.Entry> candidate = candidateReplacing(ItemStack.EMPTY, -1);
            boolean related = StaffSkills.captureEdit(boundStaff)
                    || (candidate != null && StaffSkills.captureEdit(candidate));
            if (candidate == null) {
                return false;
            }
            if (!related && !ChainAdmission.permitsStoredChange(
                    techniquesOf(StaffSkills.entries(boundStaff)), techniquesOf(candidate))) {
                return false;
            }
            return StaffSkills.replaceEntriesExact(boundStaff, candidate).accepted();
        } else if (peachMixed && player instanceof ServerPlayer peachPlayer) {
            return writePeach(peachPlayer);
        } else {
            Skill[] prepared = new Skill[4];
            boolean[] replace = new boolean[4];
            for (int slot = 0; slot < 4; slot++) {
                if (preservedChain[slot] || retrievalFrozen[slot]) {
                    continue;
                }
                List<Technique> techniques = new ArrayList<>();
                List<ShuAttribute> embryos = new ArrayList<>();
                List<Integer> assemblySlots = new ArrayList<>();
                for (int slotIndex = 0; slotIndex < Skill.CHAIN_LIMIT; slotIndex++) {
                    SkillStoneData data = SkillStoneItem.getData(gear.getItem(slot * Skill.CHAIN_LIMIT + slotIndex));
                    if (data == null || data.getTechnique() == null) {
                        continue;
                    }
                    if (data.getTechnique().getType() == TechniqueType.MAGIC) {
                        continue;
                    }
                    if (RetiredAssembly.retired(data.getTechnique())) {
                        return false;
                    }
                    if (!TechniqueAccess.allowsPlayerUse(data.getTechnique())) {
                        continue;
                    }
                    techniques.add(data.getTechnique());
                    embryos.add(data.getEmbryoAttribute());
                    assemblySlots.add(slotIndex);
                }
                if (!ChainAdmission.permitsStoredChange(swordTechniques(PlayerBoundSkills.get(serverPlayer, slot)), techniques)) {
                    return false;
                }
                replace[slot] = true;
                prepared[slot] = techniques.isEmpty()
                        ? null
                        : new Skill(techniques.get(0).getName(), SkillType.SWORD, techniques, embryos, assemblySlots);
            }
            for (int slot = 0; slot < 4; slot++) {
                if (replace[slot]) {
                    PlayerBoundSkills.set(serverPlayer, slot, prepared[slot]);
                }
            }
            BoundSkillSyncPacket.send(serverPlayer);
        }
        return true;
    }

    /** 和剑技写回相同地滤掉术法，避免旧链比较把未保存的术法石看成结构变化。 */
    private static List<Technique> swordTechniques(Skill skill) {
        List<Technique> techniques = new ArrayList<>();
        if (skill == null || skill.getTechniques() == null) {
            return techniques;
        }
        for (Technique technique : skill.getTechniques()) {
            if (technique == null || technique.getType() == TechniqueType.MAGIC) {
                continue;
            }
            techniques.add(technique);
        }
        return techniques;
    }

    private boolean writePeach(ServerPlayer serverPlayer) {
        CompoundTag root = serverPlayer.getPersistentData().getCompound("xueximod_peach_mixed_chain");
        if (peachRetrievalFrozen || PeachMixedChain.storedRetired(root)) {
            serverPlayer.displayClientMessage(Component.translatable(RetiredAssembly.RETRIEVE_FIRST), true);
            return false;
        }
        List<Technique> techniques = new ArrayList<>();
        List<ShuAttribute> embryos = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < PeachMixedChain.SLOTS; slot++) {
            SkillStoneData data = SkillStoneItem.getData(gear.getItem(slot));
            if (data == null || data.getTechnique() == null) {
                continue;
            }
            techniques.add(data.getTechnique());
            embryos.add(data.getEmbryoAttribute());
            slots.add(slot);
        }
        if (!PeachMixedChain.write(serverPlayer, techniques, embryos, slots)) {
            serverPlayer.displayClientMessage(Component.literal("这条 16 槽混合链没有通过校验"), true);
            return false;
        }
        return true;
    }

    private String peachReject(Technique technique, ItemStack stack, int gearIndex) {
        List<Technique> proposed = new ArrayList<>();
        for (int slot = 0; slot < PeachMixedChain.SLOTS; slot++) {
            ItemStack listed = slot == gearIndex ? stack : gear.getItem(slot);
            SkillStoneData data = SkillStoneItem.getData(listed);
            if (data != null && data.getTechnique() != null) {
                proposed.add(data.getTechnique());
            }
        }
        String refusal = ChainAdmission.refusal(proposed);
        if (refusal != null) {
            return "无法装配：" + refusal;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerShuData learned = PlayerShuData.get(serverPlayer);
            if (!learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                return "无法装配：还没有学会或解锁这个术式";
            }
            int level = learned.getSwordLevel();
            int cost = 0;
            for (Technique listed : proposed) {
                cost += listed.assemblyCost();
            }
            if (cost > 10 + (Math.max(level, 1) - 1) * 5) {
                return "无法装配：超出混合链容量";
            }
        }
        return null;
    }

    /** 检查这枚术式石能否放进指定装配槽。能放则返回空。 */
    private String rejectReason(ItemStack stack, int gearIndex) {
        if (retrievalBlocked(gearIndex)) {
            return Component.translatable(RetiredAssembly.RETRIEVE_FIRST).getString();
        }
        SkillStoneData data = SkillStoneItem.getData(stack);
        if (data == null || data.getTechnique() == null) {
            return "无法装配：这不是术式石";
        }
        Technique technique = data.getTechnique();
        if (!TechniqueAccess.allowsPlayerUse(technique)) {
            return TechniqueAccess.DENIAL_TEXT;
        }
        if (staff) {
            List<StaffSkills.Entry> candidate = candidateReplacing(stack, gearIndex);
            if (candidate == null) {
                return "伞条目无法识别，没有装配";
            }
            if (StaffSkills.captureEdit(boundStaff) || StaffSkills.captureEdit(candidate)) {
                return captureReject(candidate);
            }
            String staffRefusal = ChainAdmission.refusal(techniquesOf(candidate));
            if (staffRefusal != null) {
                return "无法装配：" + staffRefusal;
            }
            if (technique.getType() == TechniqueType.SWORD) {
                return "无法装配：剑术不能装入伞";
            }
            int filled = 0;
            for (int slotIndex = 0; slotIndex < gearSlots; slotIndex++) {
                if (slotIndex != gearIndex && SkillStoneItem.getData(gear.getItem(slotIndex)) != null) {
                    filled++;
                }
            }
            if (filled >= gearSlots) {
                return "无法装配：伞的槽位已满";
            }
            if (player instanceof ServerPlayer serverPlayer) {
                com.bslx.XueXiMod.player.PlayerShuData learned = com.bslx.XueXiMod.player.PlayerShuData.get(serverPlayer);
                if (!learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                    return "无法装配：还没有学会或解锁这个术式";
                }
            }
            return null;
        }
        if (peachMixed) {
            return peachReject(technique, stack, gearIndex);
        }
        if (technique.getType() == TechniqueType.MAGIC) {
            return "无法装配：术法不能装入剑技槽";
        }
        if (SwordMulticastGate.restrictsSword(technique)) {
            return SwordMulticastGate.LIMIT_KEY;
        }
        String mixedRefusal = ChainAdmission.refusal(chainWith(technique, gearIndex));
        if (mixedRefusal != null) {
            return "无法装配：" + mixedRefusal;
        }
        int chain = gearIndex / Skill.CHAIN_LIMIT;
        int cost = technique.assemblyCost();
        for (int slotIndex = 0; slotIndex < Skill.CHAIN_LIMIT; slotIndex++) {
            int index = chain * Skill.CHAIN_LIMIT + slotIndex;
            if (index == gearIndex) {
                continue;
            }
            SkillStoneData other = SkillStoneItem.getData(gear.getItem(index));
            if (other != null && other.getTechnique() != null) {
                cost += other.getTechnique().assemblyCost();
            }
        }
        int level = player instanceof ServerPlayer serverPlayer ? PlayerShuData.get(serverPlayer).getSwordLevel() : 1;
        int capacity = 10 + (Math.max(level, 1) - 1) * 5;
        if (cost > capacity) {
            return "无法装配：超出剑技容量";
        }
        return null;
    }

    /** 按捕获载体规则检查整条伞候选。草稿或就绪才放行。 */
    private String captureReject(List<StaffSkills.Entry> candidate) {
        if (candidate.size() > gearSlots) {
            return "无法装配：伞的槽位已满";
        }
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerShuData learned = PlayerShuData.get(serverPlayer);
            for (StaffSkills.Entry entry : candidate) {
                Technique listed = TechniqueManager.getById(entry.techniqueId);
                if (listed == null) {
                    return ActorCaptureTexts.UNKNOWN_ENTRY;
                }
                if (!TechniqueAccess.allowsPlayerUse(listed)) {
                    return TechniqueAccess.DENIAL_TEXT;
                }
                if (!learned.hasLearned(listed.getId()) || !learned.isUnlocked(listed)) {
                    return "无法装配：还没有学会或解锁这个术式";
                }
            }
        }
        if (candidate.isEmpty()) {
            return null;
        }
        Skill skill = StaffSkills.skillFromEntries(candidate);
        if (skill == null || skill.getTechniques().size() != candidate.size()) {
            return ActorCaptureTexts.CHAIN_MISMATCH;
        }
        CaptureCarrierCheck checked = ActorCaptureCarrierGate.inspect(skill, true, true);
        if (checked.decision() == CaptureCarrierDecision.DRAFT
                || checked.decision() == CaptureCarrierDecision.READY) {
            return null;
        }
        if (checked.decision() == CaptureCarrierDecision.NOT_APPLICABLE) {
            for (Technique listed : skill.getTechniques()) {
                if (listed != null && listed.getType() == TechniqueType.SWORD) {
                    return "无法装配：剑术不能装入伞";
                }
            }
            String mixedRefusal = ChainAdmission.refusal(skill.getTechniques());
            if (mixedRefusal != null) {
                return "无法装配：" + mixedRefusal;
            }
            return null;
        }
        return checked.playerText().isBlank() ? ActorCaptureTexts.STRUCTURE : checked.playerText();
    }

    private List<StaffSkills.Entry> candidateReplacing(ItemStack stack, int replacedIndex) {
        List<StaffSkills.Entry> candidate = new ArrayList<>();
        for (int gearCursor = 0; gearCursor < gearSlots; gearCursor++) {
            ItemStack stone = gearCursor == replacedIndex ? stack : gear.getItem(gearCursor);
            if (stone == null || stone.isEmpty()) {
                continue;
            }
            if (!stoneEmbryoRecognized(stone)) {
                return null;
            }
            SkillStoneData data = SkillStoneItem.getData(stone);
            if (data == null || data.getTechnique() == null) {
                if (stone.getItem() instanceof SkillStoneItem) {
                    return null;
                }
                continue;
            }
            if (!TechniqueAccess.allowsPlayerUse(data.getTechnique())) {
                continue;
            }
            ShuAttribute embryo = data.getEmbryoAttribute() == null ? ShuAttribute.NONE : data.getEmbryoAttribute();
            candidate.add(new StaffSkills.Entry(data.getSpellId(), embryo, gearCursor));
        }
        return candidate;
    }

    /** 用这枚石头替换指定格后，按当前槽位顺序得到完整原始链。 */
    private List<Technique> chainWith(Technique incoming, int gearIndex) {
        List<Technique> proposed = new ArrayList<>();
        int chain = gearIndex / Skill.CHAIN_LIMIT;
        int chainStart = chain * Skill.CHAIN_LIMIT;
        for (int slotIndex = 0; slotIndex < Skill.CHAIN_LIMIT; slotIndex++) {
            int listedIndex = chainStart + slotIndex;
            ItemStack listed = listedIndex == gearIndex ? ItemStack.EMPTY : gear.getItem(listedIndex);
            SkillStoneData data = SkillStoneItem.getData(listed);
            if (data != null && data.getTechnique() != null) {
                proposed.add(data.getTechnique());
            }
            if (listedIndex == gearIndex && incoming != null) {
                proposed.add(incoming);
            }
        }
        return proposed;
    }

    /** 把伞候选还原成原始术式链。无法识别的编号不进入校验。 */
    private static List<Technique> techniquesOf(List<StaffSkills.Entry> candidate) {
        List<Technique> techniques = new ArrayList<>();
        if (candidate == null) {
            return techniques;
        }
        for (StaffSkills.Entry entry : candidate) {
            Technique listed = TechniqueManager.getById(entry.techniqueId);
            if (listed != null) {
                techniques.add(listed);
            }
        }
        return techniques;
    }

    private static boolean stoneEmbryoRecognized(ItemStack stone) {
        if (stone == null || stone.isEmpty() || !(stone.getItem() instanceof SkillStoneItem)) {
            return true;
        }
        CompoundTag tag = stone.getTag();
        if (tag == null || !tag.contains(SkillStoneItem.DATA_KEY)) {
            return false;
        }
        CompoundTag data = tag.getCompound(SkillStoneItem.DATA_KEY);
        if (!data.contains("embryo_attribute")) {
            return true;
        }
        return StaffSkills.knownEmbryoId(data.getString("embryo_attribute"));
    }

    private void announceCapturedDraft() {
        if (!staff) {
            return;
        }
        String notice = StaffSkills.savedChainNotice(boundStaff);
        if (notice != null && !notice.isBlank()) {
            player.displayClientMessage(Component.literal(notice), true);
        }
    }

    private static void announcePlacementRefusal(Player player, String reason) {
        Component shown = SwordMulticastGate.LIMIT_KEY.equals(reason)
                ? Component.translatable(reason)
                : Component.literal(reason);
        player.displayClientMessage(shown, true);
    }

    private void refundUnstored(ItemStack incoming) {
        if (incoming == null || incoming.isEmpty()) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            setCarried(incoming.copy());
            return;
        }
        if (ItemStack.isSameItemSameTags(carried, incoming)
                && carried.getCount() + incoming.getCount() <= carried.getMaxStackSize()) {
            carried.grow(incoming.getCount());
            return;
        }
        if (!player.getInventory().add(incoming.copy()) && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.drop(incoming.copy(), false);
        }
    }

    private boolean boundStaffIntact() {
        if (!staff) {
            return true;
        }
        ItemStack current = player.getInventory().getItem(boundHotbar);
        if (current != boundStaff || !StaffItem.holds(current)) {
            return false;
        }
        return ((StaffItem) current.getItem()).data().slotCount() == gearSlots;
    }

    /** 伞上这一格是否该用单独取回，而不是普通拖出。 */
    public boolean retrievalReady(int gearIndex) {
        if (historicalRetrievalReady(gearIndex)) {
            return true;
        }
        if (!staff || gearIndex < 0 || gearIndex >= gearSlots || !boundStaffIntact()) {
            return false;
        }
        return requiresRetrieval(gear.getItem(gearIndex));
    }

    public boolean historicalReady(int gearIndex) {
        return historicalRetrievalReady(gearIndex);
    }

    private boolean historicalRetrievalReady(int gearIndex) {
        if (gearIndex < 0 || gearIndex >= gearSlots) {
            return false;
        }
        RetiredAssembly.Stone shown = stoneOf(gear.getItem(gearIndex));
        return shown != null && RetiredAssembly.retired(shown.id());
    }

    /** 装配槽需要单独取回时返回它的下标，否则为 -1。 */
    public int lockedGearIndex(Slot slot) {
        if (!staff || !(slot instanceof GearSlot gearSlot) || !requiresRetrieval(gearSlot.getItem())) {
            return -1;
        }
        return gearSlot.gearIndex;
    }

    /** 按钮号就是伞槽下标。只把必须单独取回的术式石交给背包或收纳。 */
    @Override
    public boolean clickMenuButton(Player clickingPlayer, int buttonId) {
        if (peachMixed && buttonId == PeachMixedChain.SLOTS && clickingPlayer instanceof ServerPlayer serverPlayer) {
            PeachZhuozhuoState.close(serverPlayer);
            serverPlayer.closeContainer();
            return true;
        }
        if (!(clickingPlayer instanceof ServerPlayer serverPlayer) || buttonId < 0 || buttonId >= gearSlots) {
            return false;
        }
        RetiredAssembly.Stone shown = stoneOf(gear.getItem(buttonId));
        if (shown != null && RetiredAssembly.retired(shown.id())) {
            return retrieveHistorical(serverPlayer, buttonId);
        }
        return staff && retrieveLocked(serverPlayer, buttonId);
    }

    /** 历史退役石每次只取一颗。放不下、重复或槽位对不上时，原链不变。 */
    private boolean retrieveHistorical(ServerPlayer serverPlayer, int gearIndex) {
        if (gearIndex < 0 || gearIndex >= gearSlots) {
            return false;
        }
        RetiredAssembly.Stone shown = stoneOf(gear.getItem(gearIndex));
        if (shown == null || !RetiredAssembly.retired(shown.id())) {
            return false;
        }
        if (peachMixed) {
            return retrievePeach(serverPlayer, gearIndex, shown);
        }
        if (staff) {
            return retrieveStaff(serverPlayer, gearIndex, shown);
        }
        return retrieveSword(serverPlayer, gearIndex, shown);
    }

    private boolean retrieveStaff(ServerPlayer serverPlayer, int gearIndex, RetiredAssembly.Stone shown) {
        if (!boundStaffIntact()) {
            return false;
        }
        ListTag raw = StaffSkills.rawTechniques(boundStaff);
        ListTag next = RetiredAssembly.prepareRemoval(raw, StaffData.SLOT_CAP, gearIndex, shown,
                visibleStaffStones(), "AssemblySlot", "AssemblySlot");
        if (next == null) {
            return false;
        }
        ItemStack moving = stone(shown.id(), shown.embryo());
        if (!roomInInventory(serverPlayer, moving) && !roomInStorage(moving)) {
            serverPlayer.displayClientMessage(Component.translatable(RetiredAssembly.NO_ROOM), true);
            return false;
        }
        CompoundTag before = boundStaff.getTag() == null ? null : boundStaff.getTag().copy();
        boolean previous = suppress;
        suppress = true;
        boolean committed = RetiredAssembly.commit(next, true,
                () -> StaffSkills.replaceRawTechniques(boundStaff, next),
                () -> giveEntire(serverPlayer, moving),
                () -> boundStaff.setTag(before == null ? null : before.copy()));
        suppress = previous;
        if (!committed) {
            return false;
        }
        suppress = true;
        gear.setItem(gearIndex, ItemStack.EMPTY);
        suppress = false;
        if (!StaffSkills.holdsRetired(boundStaff)) {
            staffRetrievalFrozen = false;
        }
        return true;
    }

    private List<RetiredAssembly.Stone> visibleStaffStones() {
        List<RetiredAssembly.Stone> visible = new ArrayList<>();
        for (int slot = 0; slot < gearSlots; slot++) {
            visible.add(stoneOf(gear.getItem(slot)));
        }
        return visible;
    }

    private boolean retrieveSword(ServerPlayer serverPlayer, int gearIndex, RetiredAssembly.Stone shown) {
        int chain = gearIndex / Skill.CHAIN_LIMIT;
        int chainSlot = gearIndex % Skill.CHAIN_LIMIT;
        CompoundTag original = rawBoundSkill(serverPlayer, chain);
        if (original == null) {
            return false;
        }
        ListTag stored = original.getList("Techniques", net.minecraft.nbt.Tag.TAG_COMPOUND);
        ListTag next = RetiredAssembly.prepareRemoval(stored, Skill.CHAIN_LIMIT, chainSlot, shown,
                visibleStones(chain), "AssemblySlot", "AssemblySlot", "Slot");
        CompoundTag saved = RetiredAssembly.withTechniques(original, next);
        if (saved == null) {
            return false;
        }
        ItemStack moving = stone(shown.id(), shown.embryo());
        if (!roomInInventory(serverPlayer, moving) && !roomInStorage(moving)) {
            serverPlayer.displayClientMessage(Component.translatable(RetiredAssembly.NO_ROOM), true);
            return false;
        }
        CompoundTag persistent = serverPlayer.getPersistentData();
        CompoundTag before = persistent.getCompound("xueximod_bound_skills").copy();
        boolean previous = suppress;
        suppress = true;
        boolean committed = RetiredAssembly.commit(next, true,
                () -> {
                    storeBoundChain(serverPlayer, chain, saved);
                    return true;
                },
                () -> giveEntire(serverPlayer, moving),
                () -> persistent.put("xueximod_bound_skills", before.copy()));
        suppress = previous;
        if (!committed) {
            return false;
        }
        suppress = true;
        gear.setItem(gearIndex, ItemStack.EMPTY);
        suppress = false;
        if (!swordChainRetired(serverPlayer, chain)) {
            retrievalFrozen[chain] = false;
        }
        if (serverPlayer.connection != null) {
            BoundSkillSyncPacket.send(serverPlayer);
        }
        return true;
    }

    private static void storeBoundChain(ServerPlayer serverPlayer, int chain, CompoundTag saved) {
        if (serverPlayer == null) {
            return;
        }
        CompoundTag root = serverPlayer.getPersistentData();
        CompoundTag bound = root.getCompound("xueximod_bound_skills");
        bound.put("BoundSkill_" + chain, saved.copy());
        root.put("xueximod_bound_skills", bound);
    }

    private boolean retrievePeach(ServerPlayer serverPlayer, int gearIndex, RetiredAssembly.Stone shown) {
        CompoundTag root = serverPlayer.getPersistentData().getCompound("xueximod_peach_mixed_chain");
        List<RetiredAssembly.Stone> visible = new ArrayList<>();
        for (int slot = 0; slot < PeachMixedChain.SLOTS; slot++) {
            visible.add(stoneOf(gear.getItem(slot)));
        }
        ListTag stored = root.getList("Entries", net.minecraft.nbt.Tag.TAG_COMPOUND);
        ListTag next = RetiredAssembly.prepareRemoval(stored, PeachMixedChain.SLOTS, gearIndex, shown, visible,
                "Slot", "Slot");
        RetiredAssembly.Retrieval retrieval = PeachMixedChain.retrieval(root);
        int source = RetiredAssembly.removableIndex(retrieval, gearIndex, shown);
        if (next == null || source < 0) {
            return false;
        }
        ItemStack moving = stone(shown.id(), shown.embryo());
        if (!roomInInventory(serverPlayer, moving) && !roomInStorage(moving)) {
            serverPlayer.displayClientMessage(Component.translatable(RetiredAssembly.NO_ROOM), true);
            return false;
        }
        CompoundTag before = root.copy();
        boolean previous = suppress;
        suppress = true;
        boolean committed = RetiredAssembly.commit(next, true,
                () -> PeachMixedChain.removeStored(serverPlayer, source),
                () -> giveEntire(serverPlayer, moving),
                () -> serverPlayer.getPersistentData().put("xueximod_peach_mixed_chain", before.copy()));
        suppress = previous;
        if (!committed) {
            return false;
        }
        suppress = true;
        gear.setItem(gearIndex, ItemStack.EMPTY);
        suppress = false;
        if (!PeachMixedChain.storedRetired(serverPlayer.getPersistentData().getCompound("xueximod_peach_mixed_chain"))) {
            peachRetrievalFrozen = false;
        }
        return true;
    }

    private static boolean swordChainRetired(ServerPlayer serverPlayer, int chain) {
        CompoundTag stored = rawBoundSkill(serverPlayer, chain);
        RetiredAssembly.Retrieval retrieval = swordRetrieval(stored);
        if (retrieval == null) {
            return false;
        }
        for (int source : retrieval.sources().values()) {
            if (RetiredAssembly.retired(retrieval.stored().getCompound(source).getString("Id"))) {
                return true;
            }
        }
        return false;
    }

    private List<RetiredAssembly.Stone> visibleStones(int chain) {
        List<RetiredAssembly.Stone> visible = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < Skill.CHAIN_LIMIT; slotIndex++) {
            visible.add(stoneOf(gear.getItem(chain * Skill.CHAIN_LIMIT + slotIndex)));
        }
        return visible;
    }

    private static RetiredAssembly.Retrieval swordRetrieval(CompoundTag raw) {
        if (raw == null) {
            return null;
        }
        ListTag techniques = raw.getList("Techniques", net.minecraft.nbt.Tag.TAG_COMPOUND);
        return RetiredAssembly.matching(techniques, Skill.CHAIN_LIMIT, "AssemblySlot", "Slot");
    }

    private static CompoundTag rawBoundSkill(ServerPlayer serverPlayer, int chain) {
        if (serverPlayer == null || chain < 0 || chain > 3) {
            return null;
        }
        CompoundTag root = serverPlayer.getPersistentData();
        if (!root.contains("xueximod_bound_skills")) {
            return null;
        }
        CompoundTag bound = root.getCompound("xueximod_bound_skills");
        String key = "BoundSkill_" + chain;
        return bound.contains(key) ? bound.getCompound(key).copy() : null;
    }

    private static RetiredAssembly.Stone stoneOf(ItemStack stack) {
        SkillStoneData data = SkillStoneItem.getData(stack);
        if (data == null || data.getTechnique() == null) {
            return null;
        }
        return new RetiredAssembly.Stone(data.getSpellId(), data.getEmbryoAttribute());
    }

    private boolean chainFrozen(int chain) {
        return chain >= 0 && chain < retrievalFrozen.length && retrievalFrozen[chain];
    }

    private boolean retrievalBlocked(int gearIndex) {
        if (staff) {
            return staffRetrievalFrozen;
        }
        if (peachMixed) {
            return peachRetrievalFrozen;
        }
        return chainFrozen(gearIndex / Skill.CHAIN_LIMIT);
    }

    /** 整份交出后才从伞和装配槽拿掉。放不下就保留原处。 */
    private boolean retrieveLocked(ServerPlayer serverPlayer, int gearIndex) {
        if (!boundStaffIntact()) {
            return false;
        }
        ItemStack stone = gear.getItem(gearIndex);
        if (!requiresRetrieval(stone)) {
            return false;
        }
        SkillStoneData data = SkillStoneItem.getData(stone);
        int listIndex = matchingStaffIndex(data, gearIndex);
        if (listIndex < 0) {
            return false;
        }
        ItemStack moving = stone.copy();
        moving.setCount(1);
        ListTag next = RetiredAssembly.withoutIndex(StaffSkills.rawTechniques(boundStaff), listIndex);
        if (next == null) {
            return false;
        }
        if (!roomInInventory(serverPlayer, moving) && !roomInStorage(moving)) {
            serverPlayer.displayClientMessage(Component.literal("背包和术式收纳都已满，还留在伞上"), true);
            return false;
        }
        CompoundTag before = boundStaff.getTag() == null ? null : boundStaff.getTag().copy();
        boolean previous = suppress;
        suppress = true;
        boolean committed = RetiredAssembly.commit(next, true,
                () -> StaffSkills.replaceRawTechniques(boundStaff, next),
                () -> giveEntire(serverPlayer, moving),
                () -> boundStaff.setTag(before == null ? null : before.copy()));
        suppress = previous;
        if (!committed) {
            return false;
        }
        suppress = true;
        gear.setItem(gearIndex, ItemStack.EMPTY);
        suppress = false;
        return true;
    }

    private int matchingStaffIndex(SkillStoneData data, int gearIndex) {
        if (data == null || data.getTechnique() == null) {
            return -1;
        }
        int occurrence = 0;
        for (int earlierIndex = 0; earlierIndex < gearIndex; earlierIndex++) {
            SkillStoneData earlier = SkillStoneItem.getData(gear.getItem(earlierIndex));
            if (sameStone(data, earlier)) {
                occurrence++;
            }
        }
        java.util.List<StaffSkills.Entry> entries = StaffSkills.entries(boundStaff);
        int seen = 0;
        for (int entryIndex = 0; entryIndex < entries.size(); entryIndex++) {
            StaffSkills.Entry entry = entries.get(entryIndex);
            if (!data.getSpellId().equals(entry.techniqueId)) {
                continue;
            }
            ShuAttribute entryEmbryo = entry.embryo == null ? ShuAttribute.NONE : entry.embryo;
            if (entryEmbryo != data.getEmbryoAttribute()) {
                continue;
            }
            if (seen == occurrence) {
                return entryIndex;
            }
            seen++;
        }
        return -1;
    }

    private static boolean sameStone(SkillStoneData left, SkillStoneData right) {
        if (left == null || right == null || left.getTechnique() == null || right.getTechnique() == null) {
            return false;
        }
        return left.getSpellId().equals(right.getSpellId()) && left.getEmbryoAttribute() == right.getEmbryoAttribute();
    }

    /** 释放定义要求手持剑时，这枚石头不能当普通物品拖出伞槽。 */
    private boolean requiresRetrieval(ItemStack stack) {
        SkillStoneData data = SkillStoneItem.getData(stack);
        if (data == null || data.getTechnique() == null) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(data.getTechnique().getId());
        return definition != null && definition.requiresHeldSword();
    }

    private boolean giveEntire(ServerPlayer serverPlayer, ItemStack moving) {
        boolean previous = suppress;
        suppress = true;
        try {
        if (roomInInventory(serverPlayer, moving)) {
            ItemStack[] before = new ItemStack[36];
            for (int slotIndex = 0; slotIndex < before.length; slotIndex++) {
                before[slotIndex] = serverPlayer.getInventory().getItem(slotIndex).copy();
            }
            ItemStack copy = moving.copy();
            serverPlayer.getInventory().add(copy);
            if (copy.isEmpty()) {
                return true;
            }
            for (int slotIndex = 0; slotIndex < before.length; slotIndex++) {
                serverPlayer.getInventory().setItem(slotIndex, before[slotIndex]);
            }
            return false;
        }
        if (!roomInStorage(moving)) {
            return false;
        }
        ItemStack[] before = new ItemStack[storage.getContainerSize()];
        for (int slotIndex = 0; slotIndex < before.length; slotIndex++) {
            before[slotIndex] = storage.getItem(slotIndex).copy();
        }
        ItemStack leftover = storage.addItem(moving.copy());
        if (!leftover.isEmpty()) {
            for (int slotIndex = 0; slotIndex < before.length; slotIndex++) {
                storage.setItem(slotIndex, before[slotIndex]);
            }
            return false;
        }
        PlayerSpellStorage.save(serverPlayer, storage);
        return true;
        } finally {
            suppress = previous;
        }
    }

    private static boolean roomInInventory(ServerPlayer serverPlayer, ItemStack moving) {
        List<ItemStack> slots = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < 36; slotIndex++) {
            slots.add(serverPlayer.getInventory().getItem(slotIndex));
        }
        return RetiredAssembly.canReceive(slots, moving);
    }

    private boolean roomInStorage(ItemStack moving) {
        List<ItemStack> slots = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < storage.getContainerSize(); slotIndex++) {
            slots.add(storage.getItem(slotIndex));
        }
        return RetiredAssembly.canReceive(slots, moving);
    }

    private int boundMenuSlot() {
        return STORAGE + gearSlots + 27 + boundHotbar;
    }

    private boolean touchesBoundStaff(int slotIndex, int button, ClickType clickType) {
        if (slotIndex == boundMenuSlot()) {
            return true;
        }
        return clickType == ClickType.SWAP && button == boundHotbar;
    }

    private boolean preservedChain(int gearIndex) {
        int chain = gearIndex / Skill.CHAIN_LIMIT;
        return chain >= 0 && chain < preservedChain.length && preservedChain[chain];
    }

    private static ItemStack stone(String techniqueId, ShuAttribute embryo) {
        Technique technique = TechniqueManager.getById(techniqueId);
        if (technique == null) {
            return ItemStack.EMPTY;
        }
        return SkillStoneItem.create(SkillStoneData.imprint(technique, embryo == null ? ShuAttribute.NONE : embryo));
    }

    private class StorageSlot extends Slot {
        private StorageSlot(SimpleContainer container, int index, int slotX, int slotY) {
            super(container, index, slotX, slotY);
        }

        /** 筛选没对上的收纳格不显示。 */
        @Override
        public boolean isActive() {
            return matchesFilter(getItem());
        }
    }

    private class GearSlot extends Slot {
        private final int gearIndex;

        private GearSlot(int gearIndex, int slotX, int slotY) {
            super(gear, gearIndex, slotX, slotY);
            this.gearIndex = gearIndex;
        }

        /** 溢出锁定、伞已换掉或这条剑技被保留时不能放入。 */
        @Override
        public boolean mayPlace(ItemStack stack) {
            if (staffLocked || !boundStaffIntact() || preservedChain(gearIndex) || retrievalBlocked(gearIndex)) {
                return false;
            }
            return rejectReason(stack, gearIndex) == null;
        }

        /** 被保留的剑技链和必须单独取回的伞槽不能直接拿起。 */
        @Override
        public boolean mayPickup(Player player) {
            if (!boundStaffIntact() || preservedChain(gearIndex) || retrievalBlocked(gearIndex)) {
                return false;
            }
            RetiredAssembly.Stone shown = stoneOf(getItem());
            if (shown != null && RetiredAssembly.retired(shown.id())) {
                return false;
            }
            return !staff || !requiresRetrieval(getItem());
        }

        private boolean preserved() {
            return preservedChain(gearIndex);
        }

        /** 先拒绝不合法的石头；写回失败则恢复原槽，不把失败结果留在伞或剑技上。 */
        @Override
        public void set(ItemStack stack) {
            if (!stack.isEmpty()) {
                String reason = rejectReason(stack, gearIndex);
                if (reason != null) {
                    announcePlacementRefusal(player, reason);
                    if (staff) {
                        refundUnstored(stack);
                    }
                    return;
                }
            }
            ItemStack previous = getItem().copy();
            super.set(stack);
            if (!writeGear()) {
                super.set(previous);
                if (previous.isEmpty()) {
                    refundUnstored(stack);
                } else if (!player.getInventory().add(stack.copy()) && player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.drop(stack.copy(), false);
                }
                player.displayClientMessage(Component.literal(ActorCaptureTexts.WRITE_KEPT), true);
                return;
            }
            announceCapturedDraft();
        }

        /** 取出后写回失败时把物品放回槽位，并收回已经拿到鼠标上的份额。 */
        @Override
        public void onTake(Player takingPlayer, ItemStack taken) {
            super.onTake(takingPlayer, taken);
            if (!writeGear()) {
                if (getItem().isEmpty() && taken != null && !taken.isEmpty()) {
                    super.set(taken.copy());
                }
                ItemStack carried = getCarried();
                if (taken != null && !taken.isEmpty() && ItemStack.isSameItemSameTags(carried, taken)) {
                    int nextCount = carried.getCount() - taken.getCount();
                    if (nextCount <= 0) {
                        setCarried(ItemStack.EMPTY);
                    } else {
                        carried.setCount(nextCount);
                    }
                }
                takingPlayer.displayClientMessage(Component.literal(ActorCaptureTexts.WRITE_KEPT), true);
                return;
            }
            announceCapturedDraft();
        }
    }
}
