package com.bslx.XueXiMod.player;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.item.ShuEmbryoItem;
import com.bslx.XueXiMod.item.StaffData;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.item.StudySlipItem;
import com.bslx.XueXiMod.gui.InsightLayout;
import com.bslx.XueXiMod.gui.InsightPanel;
import com.bslx.XueXiMod.gui.RetiredAssembly;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueAvailability;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.status.wood.peach.PeachMixedChain;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import io.netty.handler.codec.DecoderException;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import io.netty.buffer.Unpooled;

import java.nio.charset.StandardCharsets;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 学习点、历史参悟、退役入口和存档回读。不启动游戏。 */
public final class WorldInsightCheck {
    private static int assertionCount;
    private static int itemSerial;

    private WorldInsightCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        registerSamples();
        retiredEntrances();
        pointsAndReselect();
        stagePoints();
        legacySave();
        highTierParents();
        syncRoundTrip();
        oldChains();
        protocolMarker();
        staffWrites();
        insightMaterials();
        historicalRetrieval();
        insightLimits();
        insightCopy();
        insightFastPath();
        insightText();
        System.out.println("被动领悟离线检查通过");
        System.out.println("断言 " + assertionCount);
    }

    private static void registerSamples() {
        TechniqueManager.register(ModTechniques.WATER_WEEPING_ARC);
        TechniqueManager.register(ModTechniques.SWORD_THRUST);
        TechniqueManager.register(ModTechniques.FIRE_DETONATE);
        TechniqueManager.register(ModTechniques.FIRE_BURN);
        TechniqueManager.register(ModTechniques.FIRE_HEAT_UP);
        TechniqueManager.register(ModTechniques.FIRE_SEED_SOW);
        TechniqueManager.register(ModTechniques.FIRE_LIAOYUAN);
        TechniqueManager.register(ModTechniques.MAGIC_CREATE_WATER);
        TechniqueManager.register(ModTechniques.FIRE_SCORCH_FIELD);
        TechniqueManager.register(ModTechniques.FIRE_ORB);
    }

    private static void retiredEntrances() {
        check(ModTechniques.MAGIC_CREATE_WATER.availability() == TechniqueAvailability.DEVELOPMENT_ONLY,
                "生成水退出玩家入口");
        check(ModTechniques.FIRE_SCORCH_FIELD.availability() == TechniqueAvailability.DEVELOPMENT_ONLY,
                "主动灼地退出玩家入口");
        check(!TechniqueAccess.allowsPlayerUse(ModTechniques.MAGIC_CREATE_WATER), "生成水不能新获得");
        check(!TechniqueAccess.allowsPlayerUse(ModTechniques.FIRE_SCORCH_FIELD), "主动灼地不能新刻印或装配");
        check(!TechniqueAccess.playerCatalog().contains(ModTechniques.MAGIC_CREATE_WATER), "生成水不在玩家目录");
        check(!TechniqueAccess.playerCatalog().contains(ModTechniques.FIRE_SCORCH_FIELD), "主动灼地不在玩家目录");
        Skill oldChain = new Skill("旧链", SkillType.MAGIC,
                new ArrayList<>(List.of(ModTechniques.MAGIC_CREATE_WATER, ModTechniques.FIRE_SCORCH_FIELD)));
        check(!TechniqueAccess.skillAllowed(oldChain), "旧链主动执行被入口拦住");
        check(TechniqueManager.getById("magic_create_water") == ModTechniques.MAGIC_CREATE_WATER, "旧生成水编号仍能解析");
        check(TechniqueManager.getById("fire_scorch_field") == ModTechniques.FIRE_SCORCH_FIELD, "旧灼地编号仍能解析");

        PlayerShuData fresh = new PlayerShuData();
        fresh.learnTechnique("magic_create_water");
        fresh.learnTechnique("fire_scorch_field");
        check(!fresh.hasLearned("magic_create_water"), "新学习不能获得生成水");
        check(!fresh.hasLearned("fire_scorch_field"), "新学习不能获得主动灼地");
        check(!fresh.hasInsight("water_guide"), "主动学习命令不会误记被动");
    }

    private static void pointsAndReselect() {
        PlayerShuData data = new PlayerShuData();
        check(WorldInsights.points(data) == 1, "凡胎启蒙初始就有一点");
        check(WorldInsights.canLearn(data, "water_guide"), "空记录可以用凡胎点学引流");
        check(!WorldInsights.canLearn(data, "water_residue"), "空记录不能学通玄领悟");
        check(!WorldInsights.canLearn(data, "missing"), "未知领悟不能学习");
        check(WorldInsights.active(null, "water_guide") == false, "没有玩家时领悟不生效");

        data.learnTechnique("water_weeping_arc");
        data.learnTechnique("sword_thrust");
        check(WorldInsights.points(data) == 1, "多门凡胎主动只给一点");
        check(WorldInsights.canLearn(data, "water_guide"), "凡胎点可以学引流");
        check(!WorldInsights.canLearn(data, "water_residue"), "通玄领悟不能提前学");
        check(data.comprehendInsight("water_guide"), "首次参悟成功");
        check(WorldInsights.enabled(data, "water_guide"), "首次参悟立即生效");
        check(WorldInsights.points(data) == 1, "被动本身不增加领悟点");
        check(!WorldInsights.canLearn(data, "earth_ridge"), "一点被占用后不能再学");
        check(!data.comprehendInsight("water_guide"), "历史参悟不能重复建立");

        check(data.setInsightActive("water_guide", false), "可以免费换下");
        check(data.hasInsight("water_guide") && !data.insightActive("water_guide"), "换下后历史还在");
        check(WorldInsights.canLearn(data, "earth_ridge"), "换下后空点可以学另一项");
        check(data.comprehendInsight("earth_ridge"), "第二项参悟成功");
        check(!WorldInsights.canResume(data, "water_guide"), "没有空点不能重选");
        check(data.setInsightActive("earth_ridge", false), "换下第二项");
        check(WorldInsights.canResume(data, "water_guide"), "已参悟的项目可以免费重选");
        check(data.setInsightActive("water_guide", true), "重选生效");

        data.learnTechnique("fire_detonate");
        check(WorldInsights.points(data) == 2, "首次通玄主动再给一点");
        data.learnTechnique("fire_burn");
        check(WorldInsights.points(data) == 3, "首次化境主动再给一点");
        data.learnTechnique("fire_liaoyuan");
        check(WorldInsights.points(data) == 3, "同一阶段不会重复给点");
        check(data.comprehendInsight("water_residue"), "通玄点可以学余泽");
        check(data.comprehendInsight("metal_preserve"), "第三点可以学护脉");
        check(!WorldInsights.canLearn(data, "wood_attach"), "三点用完不能继续学");
        check(WorldInsights.occupied(data) == 3, "三项同时占用");
        check(WorldInsights.offers(data).size() == 8, "被动页固定列出八项");
    }

    private static void stagePoints() {
        CompoundTag tag = new CompoundTag();
        ListTag learned = new ListTag();
        learned.add(StringTag.valueOf("magic_create_water"));
        learned.add(StringTag.valueOf("fire_scorch_field"));
        tag.put("Learned", learned);
        PlayerShuData retired = new PlayerShuData();
        retired.load(tag);
        check(WorldInsights.points(retired) == 1, "退役主动不开启通玄或化境点");
        check(!WorldInsights.canLearn(retired, "water_residue"), "生成水和灼地不能作为通玄点数");
        check(!WorldInsights.canLearn(retired, "wood_attach"), "退役主动不能开启另一项通玄领悟");
        check(retired.comprehendInsight("water_guide"), "凡胎被动仍可占用初始点");
        check(WorldInsights.points(retired) == 1, "被动不把点数加成通玄");
        check(!WorldInsights.canLearn(retired, "earth_ridge"), "被动占用后没有第二个凡胎点");
    }

    private static void legacySave() {
        CompoundTag tag = new CompoundTag();
        ListTag learned = new ListTag();
        learned.add(StringTag.valueOf("fire_scorch_field"));
        learned.add(StringTag.valueOf("magic_create_water"));
        learned.add(StringTag.valueOf("water_weeping_arc"));
        tag.put("Learned", learned);
        PlayerShuData loaded = new PlayerShuData();
        loaded.load(tag);
        check(loaded.hasLearned("fire_scorch_field"), "旧灼地学习记录保留");
        check(loaded.hasLearned("magic_create_water"), "旧生成水学习记录保留");
        check(loaded.hasInsight("fire_scorch_field"), "旧主动灼地转入历史参悟");
        check(!loaded.insightActive("fire_scorch_field"), "旧记录不自动占用新领悟点");
        check(WorldInsights.points(loaded) == 1, "退役术式不提供阶段点");
        check(WorldInsights.canResume(loaded, "fire_scorch_field"), "旧灼地可用空点免费生效");

        PlayerShuData current = new PlayerShuData();
        current.learnTechnique("water_weeping_arc");
        current.comprehendInsight("water_guide");
        current.setInsightActive("water_guide", false);
        CompoundTag saved = current.save();
        PlayerShuData roundTrip = new PlayerShuData();
        roundTrip.load(saved);
        check(roundTrip.hasInsight("water_guide") && !roundTrip.insightActive("water_guide"), "换下状态可以回读");
        check(roundTrip.hasLearned("water_weeping_arc"), "主动学习记录可以回读");

        CompoundTag forged = roundTrip.save();
        ListTag onlyActive = new ListTag();
        onlyActive.add(StringTag.valueOf("wood_attach"));
        forged.put("ActiveInsights", onlyActive);
        PlayerShuData rejected = new PlayerShuData();
        rejected.load(forged);
        check(!rejected.insightActive("wood_attach"), "没有历史参悟不能直接生效");
    }

    private static void highTierParents() {
        PlayerShuData historical = new PlayerShuData();
        historical.learnTechnique("fire_heat_up");
        historical.learnTechnique("fire_seed_sow");
        check(!LearningGraph.parentsSatisfied(historical, "fire_liaoyuan"), "没有灼地历史时不能满足燎原前置");
        historical.comprehendInsight("fire_scorch_field");
        historical.setInsightActive("fire_scorch_field", false);
        check(historical.hasInsight("fire_scorch_field") && !historical.insightActive("fire_scorch_field"),
                "灼地可以只保留历史");
        check(LearningGraph.parentsSatisfied(historical, "fire_liaoyuan"), "换下后历史灼地仍满足燎原前置");
        check(LearningGraph.parentsSatisfied(historical, "fire_fentian"), "焚天沿用同一历史前置");
        check(!LearningGraph.canStudy(historical, "fire_scorch_field"), "灼地不再作为主动课程");
        check(!LearningGraph.canStudy(historical, "magic_create_water"), "生成水不再作为主动课程");
    }

    private static void syncRoundTrip() {
        PlayerShuData data = new PlayerShuData();
        data.setTypeRank(TechniqueType.SWORD, 2, 3);
        data.setTypeRank(TechniqueType.MAGIC, 4, 5);
        data.setMagicMax(40);
        data.setMagic(6);
        data.learnTechnique("water_weeping_arc");
        data.learnTechnique("fire_detonate");
        data.incrementUsage("water_weeping_arc");
        data.grantDomainPermit("fire_burn");
        data.comprehendInsight("water_guide");
        data.comprehendInsight("fire_scorch_field");
        data.setInsightActive("fire_scorch_field", false);
        ShuSyncPacket original = new ShuSyncPacket(data);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            original.encode(buffer);
            int size = buffer.readableBytes();
            check(size == ShuSyncPacket.payloadBytes(data), "同步负载长度与编码不一致");
            byte[] bytes = new byte[size];
            buffer.getBytes(buffer.readerIndex(), bytes);
            ShuSyncPacket decoded = ShuSyncPacket.decode(buffer);
            check(original.matches(decoded), "同步包读写往返不一致");
            check(!buffer.isReadable(), "往返后还有剩余字节");
            int insightAt = insightOffset(bytes);
            check(insightAt > 0 && insightAt < bytes.length, "没有定位到领悟字段");
            rejectShort(bytes, insightAt, "没有领悟字段的短包被读成空领悟");
            rejectShort(bytes, insightAt + 4, "只剩一个领悟计数时串到了后一段");
            rejectShort(bytes, bytes.length - 1, "领悟字段被截断时仍完成解码");
            byte[] extra = java.util.Arrays.copyOf(bytes, bytes.length + 1);
            FriendlyByteBuf longBuffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(extra));
            try {
                boolean threw = false;
                try {
                    ShuSyncPacket.decode(longBuffer);
                } catch (DecoderException failure) {
                    threw = failure.getMessage() != null && failure.getMessage().contains("超出已解析字段");
                }
                check(threw, "多余字节被读成别的字段");
            } finally {
                longBuffer.release();
            }
        } finally {
            buffer.release();
        }
    }

    private static void oldChains() throws Exception {
        CompoundTag stored = new CompoundTag();
        ListTag entries = new ListTag();
        entries.add(chainEntry("water_weeping_arc", 0, "water"));
        entries.add(chainEntry("magic_create_water", 3, ""));
        entries.add(chainEntry("fire_scorch_field", 5, "fire"));
        entries.add(chainEntry("sword_thrust", 8, ""));
        stored.put("Entries", entries);
        CompoundTag before = stored.copy();
        Skill skill = PeachMixedChain.executable(stored);
        check(stored.equals(before), "读取执行链不改混合链存档");
        check(skill != null && skill.routesBySegment(), "其余技能仍组成可执行混合链");
        check(skill.getTechniques().size() == 2, "退役主动不进入可执行链");
        check(skill.getTechniques().get(0) == ModTechniques.WATER_WEEPING_ARC, "引流弧仍在");
        check(skill.getTechniques().get(1) == ModTechniques.SWORD_THRUST, "突刺仍在");
        check(skill.assemblySlot(0) == 0 && skill.assemblySlot(1) == 8, "保留原槽位");
        check(skill.getEmbryo(0) == ShuAttribute.WATER, "保留原胚");

        ListTag kept = PeachMixedChain.entriesKeepingRetired(entries,
                List.of(ModTechniques.SWORD_THRUST), List.of(ShuAttribute.NONE), List.of(8));
        check(kept != null && containsId(kept, "sword_thrust") && containsId(kept, "magic_create_water")
                        && containsId(kept, "fire_scorch_field") && !containsId(kept, "water_weeping_arc"),
                "改写其他槽时保留未被占用的退役条目");
        ListTag replaced = PeachMixedChain.entriesKeepingRetired(entries,
                List.of(ModTechniques.SWORD_THRUST), List.of(ShuAttribute.NONE), List.of(3));
        check(replaced != null && !containsId(replaced, "magic_create_water") && containsId(replaced, "fire_scorch_field"),
                "玩家占用原槽时只换下该槽的退役条目");
        check(stored.equals(before), "保留计算不改原来的存档");
        ListTag rejected = PeachMixedChain.entriesKeepingRetired(entries,
                List.of(ModTechniques.MAGIC_CREATE_WATER, ModTechniques.FIRE_SCORCH_FIELD),
                List.of(ShuAttribute.NONE, ShuAttribute.FIRE), List.of(1, 2));
        check(rejected == null, "新写入退役主动被拒绝");

        Skill book = new Skill("旧书", SkillType.MAGIC, new ArrayList<>(List.of(
                ModTechniques.WATER_WEEPING_ARC, ModTechniques.MAGIC_CREATE_WATER, ModTechniques.FIRE_SCORCH_FIELD)));
        check(!TechniqueAccess.skillAllowed(book), "旧技能书不能把退役主动绑进可执行链");
        Skill clean = new Skill("新书", SkillType.MAGIC, new ArrayList<>(List.of(ModTechniques.WATER_WEEPING_ARC)));
        check(TechniqueAccess.skillAllowed(clean), "不含退役主动的技能书仍可绑定");
        check(!PeachMixedChain.admits(ModTechniques.MAGIC_CREATE_WATER), "指令和测试法器不能接纳生成水");
        check(!PeachMixedChain.admits(ModTechniques.FIRE_SCORCH_FIELD), "指令和测试法器不能接纳主动灼地");
        String bookSource = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/item/SkillBookItem.java"));
        String commandSource = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/command/ShuCommands.java"));
        check(bookSource.contains("boolean canBind(Skill skill)")
                        && bookSource.contains("TechniqueAccess.skillAllowed(skill)")
                        && bookSource.contains("if (!canBind(skill)) return false;"),
                "技能书绑定没有拒绝退役主动");
        check(commandSource.contains("if (!SkillBookItem.canBind(skill))"),
                "写书绑定指令没有拦住退役主动");
    }

    private static void protocolMarker() throws Exception {
        String network = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/ModNetwork.java"));
        check(network.contains("PROTOCOL_VERSION = \"28\""), "通道版本应为 28");
        check(network.replaceAll("\\s+", "").contains(
                "()->PROTOCOL_VERSION,PROTOCOL_VERSION::equals,PROTOCOL_VERSION::equals)"),
                "通道声明与双端版本判定应共用 PROTOCOL_VERSION");
        check(network.contains("DaozhangSyncPacket.register(CHANNEL, 24)"), "道长同步仍占用消息号 24");
        check(network.contains("SwordGuardContactPacket.register(CHANNEL, 25)"), "剑卫接触仍占用消息号 25");
        checkRegistration(network, "CastCooldownSyncPacket", 48);
        checkRegistration(network, "UmbrellaVisual", 49);
    }

    private static void checkRegistration(String network, String packet, int messageId) {
        var registrations = java.util.regex.Pattern.compile(
                "(\\w+)\\s*\\.\\s*register\\s*\\(\\s*CHANNEL\\s*,\\s*(\\d+)\\s*\\)")
                .matcher(network.replaceAll("(?s)/\\*.*?\\*/|//[^\\r\\n]*", ""));
        int matches = 0;
        while (registrations.find()) {
            boolean samePacket = packet.equals(registrations.group(1));
            boolean sameId = messageId == Integer.parseInt(registrations.group(2));
            check(samePacket == sameId, packet + " 与消息号 " + messageId + " 必须一一对应");
            if (samePacket) {
                matches++;
            }
        }
        check(matches == 1, packet + " 必须且只能注册一次");
    }

    private static void staffWrites() throws Exception {
        boot();
        ItemStack fresh = staff(0);
        check(fresh.getTag() == null, "新法杖没有根标签");
        check(!StaffSkills.add(fresh, "magic_create_water", ShuAttribute.WATER), "不能新加入生成水");
        check(!StaffSkills.add(fresh, "fire_scorch_field", ShuAttribute.FIRE), "不能新加入主动灼地");
        check(fresh.getTag() == null, "拒绝新写入不创造根标签");
        StaffSkills.ReplaceResult blocked = StaffSkills.replaceEntriesExact(fresh, List.of(
                new StaffSkills.Entry("fire_scorch_field", ShuAttribute.FIRE, 0),
                new StaffSkills.Entry("water_weeping_arc", ShuAttribute.NONE, 1)));
        check(!blocked.accepted(), "整份候选含退役主动时拒绝");
        check(fresh.getTag() == null, "拒绝替换不创造根标签或法力");

        ItemStack stored = staff(20);
        CompoundTag root = stored.getOrCreateTag();
        root.putString("other", "stay");
        root.putInt("xueximod_staff_mana", 7);
        stored.setDamageValue(4);
        ListTag techniques = new ListTag();
        techniques.add(staffEntry("magic_create_water", "water", 1));
        techniques.add(staffEntry("water_weeping_arc", "", 2));
        CompoundTag skills = new CompoundTag();
        skills.put("Techniques", techniques);
        root.put("xueximod_staff_skills", skills);
        CompoundTag before = root.copy();
        List<String> read = entryIds(StaffSkills.entries(stored));
        check(read.contains("magic_create_water") && read.contains("water_weeping_arc"), "读取仍保留旧条目");
        check(stored.getTag().equals(before), "读取不删除存量");
        check(!StaffSkills.add(stored, "fire_scorch_field", ShuAttribute.NONE), "旧法杖不能再加入灼地");
        check(stored.getTag().equals(before), "拒绝加入不改原列表和根标签");
        StaffSkills.ReplaceResult mixed = StaffSkills.replaceEntriesExact(stored, List.of(
                new StaffSkills.Entry("water_weeping_arc", ShuAttribute.NONE, 0),
                new StaffSkills.Entry("magic_create_water", ShuAttribute.WATER, 1)));
        check(!mixed.accepted(), "旧装配整份含退役时拒绝");
        check(stored.getTag().equals(before), "拒绝替换不改法杖魔力和原列表");
        check(stored.getDamageValue() == 4, "拒绝替换不改法杖损耗");
        check(StaffSkills.holdsRetired(stored), "旧法杖仍持有退役术式");
        StaffSkills.ReplaceResult omitted = StaffSkills.replaceEntriesExact(stored, List.of(
                new StaffSkills.Entry("water_weeping_arc", ShuAttribute.NONE, 0)));
        check(!omitted.accepted(), "候选漏掉退役术式时也不能整份替换");
        check(stored.getTag().equals(before), "漏写退役术式不会删除存量");
        check(StaffSkills.add(stored, "sword_thrust", ShuAttribute.NONE), "普通术式仍可追加");
        List<String> appended = entryIds(StaffSkills.entries(stored));
        check(appended.contains("magic_create_water") && appended.contains("water_weeping_arc")
                        && appended.contains("sword_thrust"),
                "追加普通术式不删除存量退役");

        ItemStack legal = staff(20);
        legal.getOrCreateTag().putString("other", "stay");
        legal.setDamageValue(3);
        StaffSkills.ReplaceResult written = StaffSkills.replaceEntriesExact(legal, List.of(
                new StaffSkills.Entry("water_weeping_arc", ShuAttribute.NONE, 2)));
        check(written.accepted(), "不含退役的整份仍可写入");
        check("stay".equals(legal.getTag().getString("other")), "成功写入保留其他根标签");
        check(legal.getDamageValue() == 3, "成功写入不改法杖损耗");
        check(entryIds(StaffSkills.entries(legal)).equals(List.of("water_weeping_arc")), "普通整份写入生效");
    }

    private static void insightMaterials() throws Exception {
        boot();
        check(StudyService.imprintCrafts(null) == null, "道长路径没有刻印台面");
        ShuEmbryoItem embryoItem = register(new ShuEmbryoItem(new net.minecraft.world.item.Item.Properties()));
        StudySlipItem slipItem = register(new StudySlipItem(
                new net.minecraft.world.item.Item.Properties(), LearningGraph.Stage.MORTAL));

        PlayerShuData wrongEmbryo = new PlayerShuData();
        Inventory wrongInventory = new Inventory(null);
        ItemStack wrongSlip = new ItemStack(slipItem);
        wrongInventory.setItem(0, wrongSlip);
        ItemStack fireEmbryo = embryo(embryoItem, ShuAttribute.FIRE);
        SimpleContainer wrongDesk = desk(fireEmbryo);
        int[] wrongNotices = {0};
        wrongDesk.addListener(container -> wrongNotices[0]++);
        int wrongChanged = wrongInventory.getTimesChanged();
        check(!StudyService.commitInsightStudy(null, wrongEmbryo, wrongInventory, "water_guide", fireEmbryo, wrongDesk),
                "原胚不符不能首学");
        check(!wrongEmbryo.hasInsight("water_guide"), "失败不建立参悟");
        check(fireEmbryo.getCount() == 1 && wrongSlip.getCount() == 1, "原胚不符不消耗材料");
        check(wrongNotices[0] == 0 && wrongInventory.getTimesChanged() == wrongChanged, "原胚不符不通知台面和背包");

        PlayerShuData missingSlip = new PlayerShuData();
        Inventory emptyInventory = new Inventory(null);
        ItemStack waterEmbryo = embryo(embryoItem, ShuAttribute.WATER);
        SimpleContainer emptyDesk = desk(waterEmbryo);
        int[] emptyNotices = {0};
        emptyDesk.addListener(container -> emptyNotices[0]++);
        int emptyChanged = emptyInventory.getTimesChanged();
        check(!StudyService.commitInsightStudy(null, missingSlip, emptyInventory, "water_guide", waterEmbryo, emptyDesk),
                "没有研习简不能首学");
        check(waterEmbryo.getCount() == 1 && emptyNotices[0] == 0
                        && emptyInventory.getTimesChanged() == emptyChanged,
                "缺少研习简不消耗、不通知");

        PlayerShuData learned = new PlayerShuData();
        Inventory inventory = new Inventory(null);
        ItemStack slip = new ItemStack(slipItem);
        inventory.setItem(0, slip);
        ItemStack embryo = embryo(embryoItem, ShuAttribute.WATER);
        SimpleContainer crafts = desk(embryo);
        int[] notices = {0};
        crafts.addListener(container -> notices[0]++);
        int changed = inventory.getTimesChanged();
        check(StudyService.commitInsightStudy(null, learned, inventory, "water_guide", embryo, crafts), "刻印台首次领悟成功");
        check(learned.insightActive("water_guide"), "首次领悟立即生效");
        check(embryo.getCount() == 0 && slip.getCount() == 0, "成功后消耗台面原胚和背包研习简");
        check(notices[0] == 1 && inventory.getTimesChanged() == changed + 1, "成功后台面容器和背包都收到变更");

        PlayerShuData daozhang = new PlayerShuData();
        Inventory bag = new Inventory(null);
        ItemStack daozhangSlip = new ItemStack(slipItem);
        bag.setItem(0, daozhangSlip);
        ItemStack bagEmbryo = embryo(embryoItem, ShuAttribute.WATER);
        SimpleContainer untouchedDesk = desk(embryo(embryoItem, ShuAttribute.WATER));
        int[] untouched = {0};
        untouchedDesk.addListener(container -> untouched[0]++);
        int bagChanged = bag.getTimesChanged();
        check(StudyService.commitInsightStudy(null, daozhang, bag, "water_guide", bagEmbryo, null), "道长背包路径可以首学");
        check(daozhang.insightActive("water_guide"), "道长路径的领悟生效");
        check(bagEmbryo.getCount() == 0 && daozhangSlip.getCount() == 0, "道长路径消耗背包材料");
        check(bag.getTimesChanged() == bagChanged + 1 && untouched[0] == 0, "道长路径只通知背包，不通知台面");
    }

    private static void boot() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError failure) {
            Bootstrap.checkBootstrapCalled(() -> "注册表没有完成离线初始化");
        }
        java.lang.reflect.Method unfreeze = net.minecraft.core.registries.BuiltInRegistries.ITEM.getClass()
                .getMethod("unfreeze");
        unfreeze.setAccessible(true);
        unfreeze.invoke(net.minecraft.core.registries.BuiltInRegistries.ITEM);
        Class<?> registryType = net.minecraft.core.registries.BuiltInRegistries.ITEM.getClass();
        java.lang.reflect.Field locked = null;
        while (registryType != null && locked == null) {
            try {
                locked = registryType.getDeclaredField("locked");
            } catch (NoSuchFieldException ignored) {
                registryType = registryType.getSuperclass();
            }
        }
        if (locked == null) {
            throw new IllegalStateException("物品注册表不能解锁");
        }
        locked.setAccessible(true);
        locked.setBoolean(net.minecraft.core.registries.BuiltInRegistries.ITEM, false);
    }

    private static ItemStack staff(int mana) {
        StaffItem item = register(new StaffItem(new StaffData(6, 0.0d, 0.0d, mana, null),
                new net.minecraft.world.item.Item.Properties()));
        return new ItemStack(item);
    }

    private static <T extends net.minecraft.world.item.Item> T register(T item) {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("xueximod", "offline_" + itemSerial++),
                item);
        return item;
    }

    private static CompoundTag staffEntry(String id, String embryo, int slot) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Id", id);
        entry.putInt("AssemblySlot", slot);
        if (!embryo.isEmpty()) {
            entry.putString("Embryo", embryo);
        }
        return entry;
    }

    private static ItemStack embryo(ShuEmbryoItem item, ShuAttribute attribute) {
        ItemStack stack = new ItemStack(item);
        ShuEmbryoItem.setAttribute(stack, attribute);
        return stack;
    }

    private static SimpleContainer desk(ItemStack embryo) {
        SimpleContainer crafts = new SimpleContainer(2);
        crafts.setItem(0, embryo);
        return crafts;
    }

    private static List<String> entryIds(List<StaffSkills.Entry> entries) {
        List<String> ids = new ArrayList<>();
        for (StaffSkills.Entry entry : entries) {
            ids.add(entry.techniqueId);
        }
        return ids;
    }

    private static CompoundTag chainEntry(String id, int slot, String embryo) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Id", id);
        entry.putInt("Slot", slot);
        if (!embryo.isEmpty()) {
            entry.putString("Embryo", embryo);
        }
        return entry;
    }

    private static boolean containsId(ListTag entries, String id) {
        for (int index = 0; index < entries.size(); index++) {
            if (id.equals(entries.getCompound(index).getString("Id"))) {
                return true;
            }
        }
        return false;
    }

    private static void historicalRetrieval() throws Exception {
        boot();
        CompoundTag duplicate = new CompoundTag();
        ListTag duplicated = new ListTag();
        duplicated.add(chainEntry("magic_create_water", 3, "water"));
        duplicated.add(chainEntry("magic_create_water", 3, "water"));
        duplicate.put("Entries", duplicated);
        check(PeachMixedChain.visible(duplicate) == null, "重复槽不能显示成可取回");
        check(PeachMixedChain.retrieval(duplicate) == null, "重复槽没有唯一取回对应");
        check(PeachMixedChain.storedRetired(duplicate), "重复槽仍保留退役存档");
        check(RetiredAssembly.withoutIndex(duplicated, 5) == null, "非法下标不删除存档");
        ListTag entries = new ListTag();
        entries.add(chainEntry("magic_create_water", 3, "water"));
        entries.add(chainEntry("sword_thrust", 8, ""));
        CompoundTag root = new CompoundTag();
        root.put("Entries", entries);
        Skill visible = PeachMixedChain.visible(root);
        check(visible != null && visible.getTechniques().get(0) == ModTechniques.MAGIC_CREATE_WATER
                        && visible.assemblySlot(0) == 3 && visible.assemblySlot(1) == 8,
                "原槽显示生成水和普通术式");
        RetiredAssembly.Retrieval retrieval = PeachMixedChain.retrieval(root);
        RetiredAssembly.Stone water = new RetiredAssembly.Stone("magic_create_water", ShuAttribute.WATER);
        int source = RetiredAssembly.removableIndex(retrieval, 3, water);
        check(source == 0, "唯一原槽可以取回");
        check(RetiredAssembly.removableIndex(retrieval, 99, water) < 0, "非法槽不能取回");
        check(RetiredAssembly.removableIndex(retrieval, 8, water) < 0, "槽位和石头不一致时不取回");
        List<RetiredAssembly.Stone> remaining = new ArrayList<>();
        for (int slot = 0; slot < PeachMixedChain.SLOTS; slot++) {
            remaining.add(slot == 8 ? new RetiredAssembly.Stone("sword_thrust", ShuAttribute.NONE) : null);
        }
        check(RetiredAssembly.onlyRemoves(retrieval, remaining, 3), "只少目标退役石时允许删除");
        ListTag next = RetiredAssembly.withoutIndex(entries, source);
        check(next != null && !containsId(next, "magic_create_water") && containsId(next, "sword_thrust"),
                "只删除取回的那一颗");
        check(root.getList("Entries", Tag.TAG_COMPOUND).size() == 2, "计算删除不改原存档");
        String menu = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/gui/SpellAssemblyMenu.java"));
        check(menu.contains("RetiredAssembly.retired(shown.id())") && menu.contains("return false;"),
                "装配槽拒绝直接拖出退役石");
        check(menu.contains("retrievalBlocked(gearIndex)"), "有退役石的链冻结其他写入");
        check(menu.contains("clickMenuButton") && menu.contains("retrieveHistorical"), "取回按钮每次处理一颗");
        check(menu.contains("prepareRemoval") && menu.contains("RetiredAssembly.commit"), "取回使用同一准备和提交");
        check(menu.contains("placeStaff(StaffSkills.slottedEntries"), "重开按显式装配格摆放");
        check(!menu.contains("compactRetrievedStaff"), "末颗取回不再压缩显式格");
        carrierFormats();
    }

    private static void carrierFormats() {
        Skill sword = new Skill("旧剑", SkillType.SWORD,
                List.of(ModTechniques.FIRE_SCORCH_FIELD, ModTechniques.SWORD_THRUST),
                List.of(ShuAttribute.FIRE, ShuAttribute.NONE),
                List.of(1, 4));
        CompoundTag serialized = sword.toNbt();
        serialized.putString("LegacyMark", "kept");
        serialized.getList("Techniques", Tag.TAG_COMPOUND).getCompound(0).putString("Unknown", "stone");
        List<RetiredAssembly.Stone> swordVisible = blank(Skill.CHAIN_LIMIT);
        RetiredAssembly.Stone scorch = new RetiredAssembly.Stone("fire_scorch_field", ShuAttribute.FIRE);
        swordVisible.set(1, scorch);
        swordVisible.set(4, new RetiredAssembly.Stone("sword_thrust", ShuAttribute.NONE));
        ListTag swordNext = RetiredAssembly.prepareRemoval(serialized.getList("Techniques", Tag.TAG_COMPOUND),
                Skill.CHAIN_LIMIT, 1, scorch, swordVisible, "AssemblySlot", "AssemblySlot", "Slot");
        CompoundTag savedSword = RetiredAssembly.withTechniques(serialized, swordNext);
        check(savedSword != null && "kept".equals(savedSword.getString("LegacyMark"))
                        && savedSword.getList("Techniques", Tag.TAG_COMPOUND).getCompound(0).getInt("AssemblySlot") == 4
                        && !savedSword.getList("Techniques", Tag.TAG_COMPOUND).getCompound(0).contains("Unknown"),
                "剑技取回保留其余原槽和未知字段");
        check(serialized.getList("Techniques", Tag.TAG_COMPOUND).getCompound(0).contains("Unknown"), "准备删除不改原始剑技");
        check(RetiredAssembly.unique(serialized.getList("Techniques", Tag.TAG_COMPOUND), Skill.CHAIN_LIMIT) == null,
                "剑技 AssemblySlot 不误认成桃木 Slot");

        ListTag legacySlots = new ListTag();
        legacySlots.add(chainEntry("magic_create_water", 2, "water"));
        legacySlots.add(chainEntry("sword_thrust", 7, ""));
        check(RetiredAssembly.unique(legacySlots, Skill.CHAIN_LIMIT, "Slot").source(2) == 0,
                "桃木和旧 Slot 格式仍可唯一对应");

        ItemStack packed = staff(12);
        ListTag packedEntries = new ListTag();
        packedEntries.add(packedEntry("fire_scorch_field", "fire"));
        CompoundTag packedOrb = packedEntry("fire_orb", "fire");
        packedOrb.putString("Unknown", "keep");
        packedEntries.add(packedOrb);
        packedEntries.add(packedEntry("magic_create_water", "water"));
        CompoundTag packedSkills = new CompoundTag();
        packedSkills.put("Techniques", packedEntries);
        packed.getOrCreateTag().put("xueximod_staff_skills", packedSkills);
        List<StaffSkills.Entry> beforeRemoval = StaffSkills.slottedEntries(packed);
        check(beforeRemoval.get(0).assemblySlot == 0 && beforeRemoval.get(2).assemblySlot == 2,
                "无格号旧伞按当前顺序对应");
        List<RetiredAssembly.Stone> packedVisible = blank(12);
        RetiredAssembly.Stone packedWater = new RetiredAssembly.Stone("magic_create_water", ShuAttribute.WATER);
        packedVisible.set(0, scorch);
        packedVisible.set(1, new RetiredAssembly.Stone("fire_orb", ShuAttribute.FIRE));
        packedVisible.set(2, packedWater);
        ListTag rawBefore = StaffSkills.rawTechniques(packed);
        ListTag first = RetiredAssembly.prepareRemoval(rawBefore, StaffData.SLOT_CAP, 0, scorch, packedVisible,
                "AssemblySlot", "AssemblySlot");
        check(first != null && first.getCompound(0).getInt("AssemblySlot") == 1
                        && first.getCompound(1).getInt("AssemblySlot") == 2
                        && "keep".equals(first.getCompound(0).getString("Unknown")),
                "无格号先固化原位再删除前颗");
        check(StaffSkills.rawTechniques(packed).equals(rawBefore), "准备阶段不写伞");
        CompoundTag beforeCommit = packed.getTag().copy();
        check(!RetiredAssembly.commit(first, true,
                        () -> StaffSkills.replaceRawTechniques(packed, first),
                        () -> false,
                        () -> packed.setTag(beforeCommit.copy())),
                "发放失败不保留半成品");
        check(packed.getTag().equals(beforeCommit), "发放失败回滚伞存档");
        check(RetiredAssembly.commit(first, true,
                        () -> StaffSkills.replaceRawTechniques(packed, first),
                        () -> true,
                        () -> packed.setTag(beforeCommit.copy())),
                "无格号第一次取回提交");
        packedVisible.set(0, null);
        ListTag second = RetiredAssembly.prepareRemoval(StaffSkills.rawTechniques(packed), StaffData.SLOT_CAP, 2,
                packedWater, packedVisible, "AssemblySlot", "AssemblySlot");
        check(RetiredAssembly.commit(second, true,
                        () -> StaffSkills.replaceRawTechniques(packed, second),
                        () -> true,
                        () -> packed.setTag(beforeCommit.copy())),
                "无格号第二次取回提交");
        List<StaffSkills.Entry> packedLeft = StaffSkills.slottedEntries(packed);
        check(packedLeft.size() == 1 && "fire_orb".equals(packedLeft.get(0).techniqueId)
                        && packedLeft.get(0).assemblySlot == 1,
                "连续两次取回后火球留在原位");

        ItemStack sparse = staff(12);
        ListTag sparseEntries = new ListTag();
        sparseEntries.add(staffEntry("fire_scorch_field", "fire", 0));
        sparseEntries.add(staffEntry("fire_orb", "fire", 2));
        sparseEntries.add(staffEntry("water_weeping_arc", "", 5));
        CompoundTag sparseSkills = new CompoundTag();
        sparseSkills.put("Techniques", sparseEntries);
        sparse.getOrCreateTag().put("xueximod_staff_skills", sparseSkills);
        List<RetiredAssembly.Stone> sparseVisible = blank(12);
        sparseVisible.set(0, scorch);
        sparseVisible.set(2, new RetiredAssembly.Stone("fire_orb", ShuAttribute.FIRE));
        sparseVisible.set(5, new RetiredAssembly.Stone("water_weeping_arc", ShuAttribute.NONE));
        ListTag sparseNext = RetiredAssembly.prepareRemoval(StaffSkills.rawTechniques(sparse), StaffData.SLOT_CAP, 0,
                scorch, sparseVisible, "AssemblySlot", "AssemblySlot");
        check(RetiredAssembly.commit(sparseNext, true,
                        () -> StaffSkills.replaceRawTechniques(sparse, sparseNext),
                        () -> true,
                        () -> {
                        }),
                "最后一颗退役取回提交");
        List<StaffSkills.Entry> sparseLeft = StaffSkills.slottedEntries(sparse);
        check(sparseLeft.size() == 2 && sparseLeft.get(0).assemblySlot == 2 && sparseLeft.get(1).assemblySlot == 5,
                "重开仍保留普通石的第3和第6格");
        List<StaffSkills.Entry> candidate = new ArrayList<>();
        for (StaffSkills.Entry entry : sparseLeft) {
            ShuAttribute embryo = entry.embryo == null ? ShuAttribute.NONE : entry.embryo;
            candidate.add(new StaffSkills.Entry(entry.techniqueId, embryo, entry.assemblySlot));
        }
        candidate.add(new StaffSkills.Entry("sword_thrust", ShuAttribute.NONE, 1));
        check(StaffSkills.replaceEntriesExact(sparse, candidate).accepted(), "编辑其他槽写回");
        List<StaffSkills.Entry> edited = StaffSkills.slottedEntries(sparse);
        check(hasSlot(edited, "fire_orb", 2) && hasSlot(edited, "water_weeping_arc", 5)
                        && hasSlot(edited, "sword_thrust", 1),
                "编辑其他槽不重排原有显式格");
        check(StaffSkills.add(sparse, "fire_orb", ShuAttribute.FIRE), "显式格之间仍可追加");
        check(hasSlot(StaffSkills.slottedEntries(sparse), "fire_orb", 2)
                        && hasSlot(StaffSkills.slottedEntries(sparse), "water_weeping_arc", 5),
                "追加不改已有显式格");

        ListTag conflicted = new ListTag();
        conflicted.add(staffEntry("fire_scorch_field", "", 2));
        conflicted.add(staffEntry("fire_orb", "", 2));
        ListTag conflictCopy = conflicted.copy();
        List<RetiredAssembly.Stone> conflictVisible = blank(12);
        conflictVisible.set(2, new RetiredAssembly.Stone("fire_scorch_field", ShuAttribute.NONE));
        ListTag forged = RetiredAssembly.prepareRemoval(conflicted, StaffData.SLOT_CAP, 2,
                new RetiredAssembly.Stone("fire_scorch_field", ShuAttribute.NONE), conflictVisible,
                "AssemblySlot", "AssemblySlot");
        boolean[] wrote = {false};
        check(forged == null && conflicted.equals(conflictCopy), "伪造重复格不产生新列表");
        check(!RetiredAssembly.commit(forged, true, () -> {
            wrote[0] = true;
            return true;
        }, () -> true, () -> {
        }), "伪造请求不提交");
        check(!wrote[0], "伪造请求没有写入");
        check(RetiredAssembly.unique(conflicted, StaffData.SLOT_CAP, "AssemblySlot") == null,
                "重复格号不能唯一取回");
        ListTag illegal = new ListTag();
        CompoundTag badType = staffEntry("fire_scorch_field", "fire", 1);
        badType.putString("AssemblySlot", "1");
        illegal.add(badType);
        check(RetiredAssembly.unique(illegal, StaffData.SLOT_CAP, "AssemblySlot") == null, "非法槽类型整份拒绝");
        check(RetiredAssembly.packed(conflicted, StaffData.SLOT_CAP) == null, "显式槽不能改按压缩顺序解释");
        List<ItemStack> fullInventory = new ArrayList<>();
        List<ItemStack> fullStorage = new ArrayList<>();
        for (int index = 0; index < 36; index++) {
            fullInventory.add(new ItemStack(Items.STONE, 64));
        }
        for (int index = 0; index < 27; index++) {
            fullStorage.add(new ItemStack(Items.STONE, 64));
        }
        ItemStack moving = new ItemStack(Items.STONE);
        boolean room = RetiredAssembly.canReceive(fullInventory, moving) || RetiredAssembly.canReceive(fullStorage, moving);
        boolean[] gave = {false};
        check(!room, "背包和收纳都满");
        check(!RetiredAssembly.commit(first, room, () -> {
            wrote[0] = true;
            return true;
        }, () -> {
            gave[0] = true;
            return true;
        }, () -> {
        }), "两处都满时不提交");
        check(!wrote[0] && !gave[0], "两处都满时不写也不发");
        ListTag mixedKeys = new ListTag();
        mixedKeys.add(staffEntry("fire_scorch_field", "fire", 0));
        mixedKeys.add(chainEntry("sword_thrust", 1, ""));
        check(RetiredAssembly.matching(mixedKeys, Skill.CHAIN_LIMIT, "AssemblySlot", "Slot") == null,
                "两种槽键混用时拒绝取回");
        ListTag inconsistent = new ListTag();
        inconsistent.add(staffEntry("fire_scorch_field", "fire", 0));
        CompoundTag wrongType = packedEntry("sword_thrust", "");
        wrongType.putString("AssemblySlot", "1");
        inconsistent.add(wrongType);
        check(RetiredAssembly.matching(inconsistent, Skill.CHAIN_LIMIT, "AssemblySlot") == null,
                "同名槽类型不一致时拒绝取回");
    }

    private static List<RetiredAssembly.Stone> blank(int count) {
        List<RetiredAssembly.Stone> visible = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            visible.add(null);
        }
        return visible;
    }

    private static boolean hasSlot(List<StaffSkills.Entry> entries, String id, int slot) {
        for (StaffSkills.Entry entry : entries) {
            if (id.equals(entry.techniqueId) && entry.assemblySlot == slot) {
                return true;
            }
        }
        return false;
    }

    private static CompoundTag packedEntry(String id, String embryo) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Id", id);
        if (!embryo.isEmpty()) {
            entry.putString("Embryo", embryo);
        }
        return entry;
    }

    private static void insightLimits() {
        PlayerShuData data = new PlayerShuData();
        data.learnTechnique("water_weeping_arc");
        ListTag comprehended = new ListTag();
        ListTag active = new ListTag();
        for (WorldInsights.Insight insight : WorldInsights.Insight.values()) {
            comprehended.add(StringTag.valueOf(insight.id()));
            active.add(StringTag.valueOf(insight.id()));
        }
        CompoundTag tag = data.save();
        tag.put("ComprehendedInsights", comprehended);
        tag.put("ActiveInsights", active);
        PlayerShuData loaded = new PlayerShuData();
        loaded.load(tag);
        check(loaded.comprehendedInsights().size() == 8, "异常存档保留全部学习历史");
        check(loaded.activeInsights().size() == 1, "凡胎主动只能恢复一个生效项");
        check(loaded.insightActive("water_guide"), "按存档顺序保留先写入的生效项");
        check(!loaded.insightActive("earth_ridge"), "超出点数的后续项不生效");
        check(loaded.hasLearned("water_weeping_arc"), "点数恢复不删除主动学习记录");
        String retained = loaded.activeInsights().iterator().next();
        check(loaded.setInsightActive(retained, false), "合法换下仍可用");
        check(loaded.setInsightActive("earth_ridge", true), "空出的点仍可合法换上");
        check(WorldInsights.occupied(loaded) == 1, "恢复后仍只占用可用点数");

        int left = InsightLayout.left(320);
        int top = InsightLayout.top(240);
        check(InsightLayout.PANEL_HEIGHT == 252, "领悟页固定高252");
        check(left >= 0 && left + InsightLayout.PANEL_WIDTH <= 320, "320宽能放下领悟页");
        check(top + InsightLayout.PANEL_HEIGHT <= 240, "320x240 底边不超出屏幕");
        check(top + InsightLayout.TITLE_Y >= 0, "320x240 标题仍可见");
        int backY = InsightLayout.backY(top);
        check(backY >= top && backY + InsightLayout.BACK_HEIGHT <= top + InsightLayout.PANEL_HEIGHT,
                "返回按钮在固定面板内");
        check(backY >= 0 && backY + InsightLayout.BACK_HEIGHT <= 240, "320x240 返回可见可点");
        int lastRow = InsightLayout.rowY(top, InsightLayout.ROW_COUNT - 1);
        check(lastRow >= 0, "320x240 末行可见");
        check(lastRow + InsightLayout.ROW_BUTTON_HEIGHT < backY, "八行按钮不和返回重叠");
        check(InsightLayout.rowY(top, 0) == top + InsightLayout.HEADER_HEIGHT, "绘制与点击共用首行");
        int narrowLeft = InsightLayout.left(240);
        int narrowTop = InsightLayout.top(240);
        check(narrowLeft + InsightLayout.ROW_BUTTON_X + InsightLayout.ROW_BUTTON_WIDTH <= 240,
                "240宽行按钮仍可点");
        check(InsightLayout.backX(narrowLeft) + InsightLayout.BACK_WIDTH <= 240, "240宽返回仍可点");
        check(8 + InsightPanel.rowTextWidth() <= InsightLayout.ROW_BUTTON_X, "行文案停在按钮前");
        check(InsightPanel.controlLabelLimit(InsightLayout.ROW_BUTTON_WIDTH) < InsightLayout.ROW_BUTTON_WIDTH,
                "按钮文字留在按钮内");
        check(InsightPanel.headerTextLimit(240) == Math.min(InsightLayout.PANEL_WIDTH - 16, 240 - narrowLeft - 8),
                "240宽标题不画出屏幕");
        int narrowBack = InsightLayout.backY(narrowTop);
        check(narrowBack >= 0 && narrowBack + InsightLayout.BACK_HEIGHT <= 240, "240高返回仍可点");
        int narrowLast = InsightLayout.rowY(narrowTop, InsightLayout.ROW_COUNT - 1);
        check(narrowLast - 2 >= 0 && narrowLast - 2 + InsightLayout.ROW_BUTTON_HEIGHT <= 240,
                "240高末行按钮仍可点");
        check(narrowLast + InsightLayout.ROW_BUTTON_HEIGHT < narrowBack, "240高按钮不压返回");
    }

    private static void insightCopy() throws Exception {
        String language = Files.readString(Path.of("src/main/resources/assets/xueximod/lang/zh_cn.json"), StandardCharsets.UTF_8);
        check(language.contains("施放垂丝落水时，水流会顺势汇向相邻低洼。"), "引流文案");
        check(language.contains("对临时浅洼施放旋流，消耗浅洼即可起卷。"), "余泽文案");
        check(language.contains("在自然河流或瀑布处顺流施术，可恢复水势。"), "借势文案");
        check(language.contains("火法落在泥土和沙地上，会让地面发烫伤人。热光束持续照在同一块普通石头的顶面，也能把它灼红，深板岩不行。"), "灼地文案");
        check(language.contains("在墙根或狭道施放蔷薇伏棘，会收束布设。"), "附生文案");
        check(language.contains("岩槌触地时，会筑起短暂挡路的土垄。"), "起垄文案");
        check(language.contains("用岩槌再击己方已起土垄，可延长留存时间。"), "夯土文案");
        check(language.contains("带崩地的破坏生效时，只清可破围岩、留下矿石。"), "护脉文案");
    }

    private static void insightFastPath() throws Exception {
        ScanCount empty = new ScanCount();
        empty.load(new CompoundTag());
        check(empty.scans == 0, "没有生效项时不扫描已学阶段");
        check(empty.activeInsights().isEmpty(), "空记录不产生生效项");

        ScanCount one = loaded(
                List.of("fire_detonate", "fire_burn"),
                List.of("water_guide", "earth_ridge"),
                List.of("water_guide"));
        check(one.scans == 0, "一个有效项不扫描已学阶段");
        check(one.insightActive("water_guide") && !one.insightActive("earth_ridge"), "一个有效项原样保留");
        check(one.hasLearned("fire_burn"), "快路径不删除主动学习记录");

        one.scans = 0;
        replaceActive(one, "water_guide", "not_insight");
        check(one.scans == 0, "一个有效项夹杂非法项时仍不扫描");
        check(one.insightActive("water_guide") && one.activeInsights().size() == 1, "非法项被去掉且不新增");
        check(one.hasInsight("earth_ridge"), "清掉非法项时保留学习历史");

        ScanCount trimmed = loaded(
                List.of(),
                List.of("earth_ridge", "water_guide", "water_residue"),
                List.of("earth_ridge", "water_guide", "water_residue"));
        check(trimmed.scans == 1, "多项按真实点数只扫描一次");
        check(trimmed.activeInsights().size() == 1 && trimmed.insightActive("earth_ridge"), "无主动时只保留先写入的一项");
        check(trimmed.hasInsight("water_residue") && !trimmed.insightActive("water_residue"), "裁掉的项仍保留历史");

        ScanCount mystic = loaded(
                List.of("fire_detonate"),
                List.of("water_residue", "earth_ridge", "wood_attach"),
                List.of("water_residue", "earth_ridge", "wood_attach"));
        check(mystic.scans == 1, "通玄点数也只扫描一次");
        check(mystic.insightActive("water_residue") && mystic.insightActive("earth_ridge"), "两点保留前两项");
        check(!mystic.insightActive("wood_attach") && mystic.hasInsight("wood_attach"), "第三项只留历史");

        ScanCount page = new ScanCount();
        page.learnTechnique("fire_burn");
        page.scans = 0;
        List<WorldInsights.Offer> transcendentOnly = WorldInsights.offers(page);
        check(page.scans == 1, "被动页一次扫描全部阶段");
        check(transcendentOnly.get(0).points() == 2, "化境主动连同凡胎点一起给出");
        for (WorldInsights.Offer offer : transcendentOnly) {
            if (offer.stage() == LearningGraph.Stage.MORTAL) {
                check(offer.stageOpen(), offer.id() + "凡胎页开启");
            } else {
                check(!offer.stageOpen(), offer.id() + "没有通玄主动时不开启");
            }
        }
        page.learnTechnique("fire_detonate");
        page.scans = 0;
        List<WorldInsights.Offer> both = WorldInsights.offers(page);
        check(page.scans == 1, "两阶段仍是一次扫描");
        check(both.get(0).points() == 3, "通玄和化境同次扫描都计入");
        check(both.stream().anyMatch(offer -> offer.id().equals("water_residue") && offer.stageOpen()),
                "通玄领悟页随通玄主动开启");

        LinkedHashSet<String> comprehended = new LinkedHashSet<>(List.of("water_residue", "earth_ridge", "water_guide"));
        PlayerShuData viewed = PlayerShuData.view(Set.of("fire_detonate"), comprehended, new LinkedHashSet<>(comprehended));
        check(viewed.activeInsights().size() == 2, "同步视图按点数裁限");
        check(viewed.insightActive("water_residue") && viewed.insightActive("earth_ridge"), "同步视图保留写入顺序");
        check(!viewed.insightActive("water_guide") && viewed.hasInsight("water_guide"), "同步视图不删除历史");
        PlayerShuData single = PlayerShuData.view(Set.of("fire_burn"), Set.of("earth_ridge"), Set.of("earth_ridge"));
        check(single.insightActive("earth_ridge"), "同步视图的一个有效项直接保留");
    }

    private static void insightText() throws Exception {
        JsonObject chinese = language("zh_cn.json");
        JsonObject english = language("en_us.json");
        String chineseRaw = Files.readString(Path.of("src/main/resources/assets/xueximod/lang/zh_cn.json"), StandardCharsets.UTF_8);
        check(occurrences(chineseRaw, "\"shu.attribute.none\"") == 1, "属性无只保留最早一项");
        check(!chineseRaw.contains("\"shu.attribute.none\": \"无属性\""), "较晚的无属性译文已删除");
        for (String attribute : List.of("none", "wood", "fire", "water", "earth", "metal")) {
            check(occurrences(chineseRaw, "\"shu.attribute." + attribute + "\"") == 1, attribute + "没有重复中文键");
        }
        String[][] copy = {
                {"message.xueximod.insight.unavailable", "现在不能调整这项领悟", "Cannot adjust this Insight right now"},
                {"message.xueximod.insight.points", "领悟点已经用完", "Out of Insight points"},
                {"message.xueximod.insight.learned", "已领悟「%s」", "Learned Insight \"%s\""},
                {"message.xueximod.insight.resumed", "「%s」已经生效", "\"%s\" is now active"},
                {"message.xueximod.insight.rested", "「%s」已经换下，参悟记录仍在", "\"%s\" unequipped, still learned"},
                {"gui.xueximod.insight.open", "领悟", "Insight"},
                {"gui.xueximod.insight.title", "被动领悟", "Passive Insights"},
                {"gui.xueximod.insight.points", "占用 %s / 当前 %s，上限 %s", "Used %s / Current %s, Max %s"},
                {"gui.xueximod.insight.hint", "首次学习消耗对应原胚和研习简，重选免费", "Costs embryo & study slip once, free swap"},
                {"gui.xueximod.insight.learn", "学习", "Learn"},
                {"gui.xueximod.insight.activate", "生效", "Activate"},
                {"gui.xueximod.insight.rest", "换下", "Unequip"},
                {"gui.xueximod.insight.back", "返回", "Back"},
                {"gui.xueximod.insight.active", "生效中", "Active"},
                {"gui.xueximod.insight.history", "已参悟，可重选", "Learned, can re-equip"},
                {"gui.xueximod.insight.ready", "可以学习", "Can Learn"},
                {"gui.xueximod.insight.stage_locked", "阶段未到", "Stage Locked"},
                {"gui.xueximod.insight.point_locked", "领悟点不足", "Need Points"},
                {"shu.attribute.none", "无", "None"},
                {"shu.attribute.wood", "木", "Wood"},
                {"shu.attribute.fire", "火", "Fire"},
                {"shu.attribute.water", "水", "Water"},
                {"shu.attribute.earth", "土", "Earth"},
                {"shu.attribute.metal", "金", "Metal"}
        };
        for (String[] row : copy) {
            check(row[1].equals(chinese.get(row[0]).getAsString()), "中文保留 " + row[0]);
            check(row[2].equals(english.get(row[0]).getAsString()), "英文补齐 " + row[0]);
            check(placeholders(row[1]) == placeholders(row[2]), row[0] + " 的 %s 数量不一致");
        }
        String[] names = {
                "Current Draw", "Lingering Grace", "Ride Momentum", "Scorched Earth",
                "Clinging Growth", "Earth Ridge", "Rammed Earth", "Meridian Ward"
        };
        WorldInsights.Insight[] insights = WorldInsights.Insight.values();
        check(insights.length == names.length, "领悟名称数量不是八项");
        for (int index = 0; index < insights.length; index++) {
            WorldInsights.Insight insight = insights[index];
            check(insight.displayName().equals(chinese.get(insight.nameKey()).getAsString()), insight.id() + "中文名");
            check(names[index].equals(english.get(insight.nameKey()).getAsString()), insight.id() + "英文名");
            check(insight.nameKey().equals("gui.xueximod.insight." + insight.id() + ".name"), insight.id() + "名称键");
        }
        String[][] descriptions = {
                {"water_guide", "施放垂丝落水时，水流会顺势汇向相邻低洼。", "When Weeping Thread lands, the water gathers toward the neighboring low ground."},
                {"water_residue", "对临时浅洼施放旋流，消耗浅洼即可起卷。", "Cast a vortex on a temporary shallow pool to consume it and raise a swirl."},
                {"water_borrow", "在自然河流或瀑布处顺流施术，可恢复水势。", "Cast with the flow at a natural river or waterfall to recover water momentum."},
                {"fire_scorch_field", "火法落在泥土和沙地上，会让地面发烫伤人。热光束持续照在同一块普通石头的顶面，也能把它灼红，深板岩不行。", "Fire spells heat dirt and sand into searing ground that hurts. Heat Beam also scorches the top of a regular stone red-hot when held on the same block, but deepslate won't heat up."},
                {"wood_attach", "在墙根或狭道施放蔷薇伏棘，会收束布设。", "Casting Rose Thorn in a narrow passage or against a wall gathers its placement."},
                {"earth_ridge", "岩槌触地时，会筑起短暂挡路的土垄。", "When the stone hammer touches ground, it raises a brief earthen ridge."},
                {"earth_compact", "用岩槌再击己方已起土垄，可延长留存时间。", "Strike your own ridge again with the stone hammer to make it last longer."},
                {"metal_preserve", "带崩地的破坏生效时，只清可破围岩、留下矿石。", "Collapse clears only breakable surrounding rock and leaves the ore."}
        };
        for (String[] row : descriptions) {
            String key = "gui.xueximod.insight." + row[0] + ".desc";
            check(row[1].equals(chinese.get(key).getAsString()), row[0] + "中文悬停未改");
            check(row[2].equals(english.get(key).getAsString()), row[0] + "英文悬停未改");
        }
        check("凡胎".equals(chinese.get("gui.xueximod.daozhang.stage.mortal").getAsString()), "凡胎阶段译文保留");
        check("Mortal".equals(english.get("gui.xueximod.daozhang.stage.mortal").getAsString()), "Mortal阶段译文保留");
        check("通玄".equals(chinese.get("gui.xueximod.daozhang.stage.mystic").getAsString()), "通玄阶段译文保留");
        check("Mystic".equals(english.get("gui.xueximod.daozhang.stage.mystic").getAsString()), "Mystic阶段译文保留");
        check("化境".equals(chinese.get("gui.xueximod.daozhang.stage.transcendent").getAsString()), "化境阶段译文保留");
        check("Transcendent".equals(english.get("gui.xueximod.daozhang.stage.transcendent").getAsString()), "Transcendent阶段译文保留");

        TranslatableContents learned = translated(WorldInsights.messageLearned(WorldInsights.insight("water_guide")));
        check("message.xueximod.insight.learned".equals(learned.getKey()), "学习消息键");
        check("已领悟「%s」".equals(learned.getFallback()), "学习消息回退中文");
        check(learned.getArgs().length == 1, "学习消息只有一个名字参数");
        TranslatableContents learnedName = translated((Component) learned.getArgs()[0]);
        check("gui.xueximod.insight.water_guide.name".equals(learnedName.getKey()), "学习消息使用名称键");
        check("引流".equals(learnedName.getFallback()), "名称缺失时回退引流");
        TranslatableContents resumed = translated(WorldInsights.messageResumed(WorldInsights.insight("earth_ridge")));
        check("「%s」已经生效".equals(resumed.getFallback()) && resumed.getArgs().length == 1, "生效消息回退");
        check("起垄".equals(translated((Component) resumed.getArgs()[0]).getFallback()), "生效消息回退起垄");
        TranslatableContents rested = translated(WorldInsights.messageRested(WorldInsights.insight("metal_preserve")));
        check("「%s」已经换下，参悟记录仍在".equals(rested.getFallback()), "换下消息回退");
        check("护脉".equals(translated((Component) rested.getArgs()[0]).getFallback()), "换下消息回退护脉");
        check("现在不能调整这项领悟".equals(translated(WorldInsights.messageUnavailable()).getFallback()), "拒绝消息回退");
        check("领悟点已经用完".equals(translated(WorldInsights.messagePoints()).getFallback()), "点数消息回退");
        TranslatableContents points = translated(WorldInsights.pointsText(1, 2, 3));
        check("占用 %s / 当前 %s，上限 %s".equals(points.getFallback()) && points.getArgs().length == 3, "点数行三个参数");
        check("被动领悟".equals(translated(WorldInsights.titleText()).getFallback()), "标题回退");
        check("无".equals(translated(WorldInsights.attributeText(ShuAttribute.NONE)).getFallback()), "无属性回退最早译文");
        check("金".equals(translated(WorldInsights.attributeText(ShuAttribute.METAL)).getFallback()), "金属性回退");
        String study = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/player/StudyService.java"), StandardCharsets.UTF_8);
        check(study.contains("WorldInsights.messageLearned(insight)"), "首次领悟消息走回退翻译");
        check(study.contains("WorldInsights.messageResumed(insight)"), "重选生效消息走回退翻译");
        check(study.contains("WorldInsights.messageRested(insight)"), "换下消息走回退翻译");
        check(!study.contains("Component.translatable(\"message.xueximod.insight."), "领悟消息不再无回退直译");
        String commands = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/command/ShuCommands.java"), StandardCharsets.UTF_8);
        check(commands.contains("§c现在不能领悟「") && commands.contains("insight.displayName()"), "旧指令仍用中文名");
        check(commands.contains("§a已领悟: ") && commands.contains("§a已生效: ") && commands.contains("§a已换下: "),
                "旧指令文案保留");
        check(!commands.contains("message.xueximod.insight."), "旧指令不改走新消息键");
        String network = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/ModNetwork.java"), StandardCharsets.UTF_8);
        check(network.contains("PROTOCOL_VERSION = \"28\""), "通道版本应为 28");
        String imprint = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/gui/ImprintDeskScreen.java"), StandardCharsets.UTF_8);
        check(imprint.contains("Component.translatable(\"gui.xueximod.insight.open\").getString()"),
                "刻印台领悟角标与道长共用翻译键");
        check(!imprint.contains("drawCornerButton(guiGraphics, width - 176, 8, \"\\u9886\\u609f\""),
                "刻印台角标不再写死中文");
        check(imprint.contains("contains(mouseX, mouseY, width - 176, 8, 52, 18)"), "刻印台领悟点击区仍是52x18");
        check(english.get("gui.xueximod.insight.open").getAsString().equals("Insight"), "刻印台英文角标是 Insight");
        check(vanillaGlyphWidth("Insight") <= 48, "Insight 留在52宽角标内");
    }

    private static ScanCount loaded(List<String> learned, List<String> comprehended, List<String> active) {
        CompoundTag tag = new CompoundTag();
        tag.put("Learned", strings(learned));
        tag.put("ComprehendedInsights", strings(comprehended));
        tag.put("ActiveInsights", strings(active));
        ScanCount data = new ScanCount();
        data.load(tag);
        return data;
    }

    private static ListTag strings(List<String> values) {
        ListTag list = new ListTag();
        for (String value : values) {
            list.add(StringTag.valueOf(value));
        }
        return list;
    }

    private static void replaceActive(PlayerShuData data, String... ids) throws Exception {
        Field field = PlayerShuData.class.getDeclaredField("activeInsights");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Set<String> active = (Set<String>) field.get(data);
        active.clear();
        for (String id : ids) {
            active.add(id);
        }
        Method reconcile = PlayerShuData.class.getDeclaredMethod("reconcileInsights");
        reconcile.setAccessible(true);
        reconcile.invoke(data);
    }

    private static JsonObject language(String fileName) throws Exception {
        String text = Files.readString(Path.of("src/main/resources/assets/xueximod/lang", fileName), StandardCharsets.UTF_8);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int from = 0;
        while (from >= 0) {
            int found = text.indexOf(token, from);
            if (found < 0) {
                return count;
            }
            count++;
            from = found + token.length();
        }
        return count;
    }

    private static int placeholders(String text) {
        int count = 0;
        for (int index = 0; index < text.length() - 1; index++) {
            if (text.charAt(index) == '%' && text.charAt(index + 1) == 's') {
                count++;
            }
        }
        return count;
    }

    private static int vanillaGlyphWidth(String text) throws Exception {
        int[] advances = {
                0, 2, 5, 6, 6, 6, 6, 3, 5, 5, 5, 6, 2, 6, 2, 6,
                6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 2, 2, 5, 6, 5, 6,
                7, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,
                6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 4, 6, 6,
                3, 6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6, 6, 6,
                6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6, 5, 2, 5, 7
        };
        int width = 0;
        for (int index = 0; index < text.length(); index++) {
            int code = text.charAt(index);
            check(code >= 32 && code < 32 + advances.length, "角标宽度只核对原版英文");
            width += advances[code - 32];
        }
        return width;
    }

    private static TranslatableContents translated(Component component) {
        check(component.getContents() instanceof TranslatableContents, "文本不是可回退翻译");
        return (TranslatableContents) component.getContents();
    }

    private static final class ScanCount extends PlayerShuData {
        private int scans;

        @Override
        public Set<String> getLearnedTechniqueIds() {
            scans++;
            return super.getLearnedTechniqueIds();
        }
    }

    private static int insightOffset(byte[] bytes) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        try {
            for (int index = 0; index < 6; index++) {
                buffer.readInt();
            }
            skipTexts(buffer);
            int usageCount = buffer.readInt();
            for (int index = 0; index < usageCount; index++) {
                buffer.readUtf();
                buffer.readInt();
            }
            skipTexts(buffer);
            return buffer.readerIndex();
        } finally {
            buffer.release();
        }
    }

    private static void skipTexts(FriendlyByteBuf buffer) {
        int count = buffer.readInt();
        for (int index = 0; index < count; index++) {
            buffer.readUtf();
        }
    }

    private static void rejectShort(byte[] bytes, int length, String label) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes, 0, length));
        try {
            boolean threw = false;
            try {
                ShuSyncPacket.decode(buffer);
            } catch (DecoderException failure) {
                threw = true;
            }
            check(threw, label);
        } finally {
            buffer.release();
        }
    }

    private static void check(boolean passed, String label) {
        assertionCount++;
        if (!passed) {
            throw new IllegalStateException(label);
        }
    }
}
