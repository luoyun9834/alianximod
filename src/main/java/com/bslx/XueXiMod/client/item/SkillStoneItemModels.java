package com.bslx.XueXiMod.client.item;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.gui.TechniqueIconTextures;
import com.bslx.XueXiMod.item.SkillStoneItem;
import com.bslx.XueXiMod.shu.SkillStoneData;
import com.bslx.XueXiMod.shu.Technique;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 有术式数据的技能石用已有术式图标替换背包、手持和掉落外观。
 * 缺失图标时回退分类图；这是功能占位，还没有原胚色边框。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SkillStoneItemModels {
    private static final ModelResourceLocation INVENTORY_MODEL = new ModelResourceLocation(
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "skill_stone"), "inventory");

    private SkillStoneItemModels() {
    }

    @SubscribeEvent
    public static void replaceInventoryModel(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
        BakedModel original = models.get(INVENTORY_MODEL);
        if (original == null) {
            return;
        }
        models.put(INVENTORY_MODEL, new SkillStoneModel(original));
    }

    private static final class SkillStoneModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides resolver = new IconResolver();
        private final Map<ResourceLocation, BakedModel> icons = new HashMap<>();

        private SkillStoneModel(BakedModel original) {
            super(original);
        }

        @Override
        public ItemOverrides getOverrides() {
            return resolver;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext transform, PoseStack pose, boolean leftHand) {
            getTransforms().getTransform(transform).apply(leftHand, pose);
            return this;
        }

        private final class IconResolver extends ItemOverrides {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                      @Nullable LivingEntity entity, int seed) {
                SkillStoneData data = SkillStoneItem.getData(stack);
                if (data == null) {
                    BakedModel blank = originalModel.getOverrides().resolve(
                            originalModel, stack, level, entity, seed);
                    return blank == null ? originalModel : blank;
                }
                Technique technique = data.getTechnique();
                TextureAtlas atlas = Minecraft.getInstance().getModelManager()
                        .getAtlas(TextureAtlas.LOCATION_BLOCKS);
                TextureAtlasSprite missing = atlas.getSprite(MissingTextureAtlasSprite.getLocation());
                ResourceLocation icon = TechniqueIconTextures.select(
                        technique, spriteId -> atlas.getSprite(itemSprite(spriteId)) != missing);
                ResourceLocation spriteId = icon == null
                        ? MissingTextureAtlasSprite.getLocation() : itemSprite(icon);
                TextureAtlasSprite sprite = atlas.getSprite(spriteId);
                return icons.computeIfAbsent(sprite.contents().name(), ignored -> bake(sprite));
            }

            private BakedModel bake(TextureAtlasSprite sprite) {
                List<BakedQuad> quads = UnbakedGeometryHelper.bakeElements(
                        UnbakedGeometryHelper.createUnbakedItemElements(0, sprite.contents()),
                        spriteMaterials(sprite), BlockModelRotation.X0_Y0,
                        INVENTORY_MODEL);
                SimpleBakedModel.Builder builder = new SimpleBakedModel.Builder(
                        false,
                        originalModel.usesBlockLight(),
                        originalModel.isGui3d(),
                        originalModel.getTransforms(),
                        ItemOverrides.EMPTY)
                        .particle(sprite);
                for (BakedQuad quad : quads) {
                    builder.addUnculledFace(quad);
                }
                return builder.build(new RenderTypeGroup(
                        RenderType.translucent(),
                        Sheets.translucentItemSheet(),
                        Sheets.translucentCullBlockSheet()));
            }
        }
    }

    private static ResourceLocation itemSprite(ResourceLocation texture) {
        String path = texture.getPath();
        if (path.startsWith("textures/")) {
            path = path.substring("textures/".length());
        }
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - ".png".length());
        }
        return ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), path);
    }

    private static Function<Material, TextureAtlasSprite> spriteMaterials(TextureAtlasSprite sprite) {
        return material -> sprite;
    }
}
