package com.bslx.XueXiMod.item;

import java.util.List;

import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** 只认主手上带标记、且只装一张灵符的测试法杖。普通法杖和未标记测试法杖保持原释放。 */
public final class DaojueChargeStaff {
    public static final String MARK = "xueximod_daojue_charge";
    public static final String MISSILE = "magic_arcane_missile";

    private DaojueChargeStaff() {
    }

    public static boolean marked(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != ModItems.test_staff.get()) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(MARK, Tag.TAG_BYTE) && tag.getByte(MARK) == 1 && singleMissile(stack);
    }

    private static boolean singleMissile(ItemStack stack) {
        if (StaffSkills.rawEntryFault(stack) != null || !StaffSkills.matchesSkill(stack, StaffSkills.asSkill(stack))) {
            return false;
        }
        List<StaffSkills.Entry> entries = StaffSkills.entries(stack);
        if (entries.size() != 1 || !MISSILE.equals(entries.get(0).techniqueId)) {
            return false;
        }
        Technique technique = TechniqueManager.getById(MISSILE);
        return TechniqueAccess.allowsPlayerUse(technique);
    }
}
