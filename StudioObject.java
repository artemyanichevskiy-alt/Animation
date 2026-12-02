package com.animstudio;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.world.World;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

public class StudioObject {
    public String type = "block"; // "block" или "player"
    public String blockId = "minecraft:stone";
    public String skinPath;
    public boolean slim;
    public String mobId = "minecraft:zombie";
    public String itemId = "minecraft:diamond_sword";
    public String modelName = "";
    public String text = "Текст";
    public int textColor = 0xFFFFFF;
    /** x, y, z, поворот Y, наклон X, размер X, размер Y, размер Z, прозрачность (0-1) */
    public float[] t = new float[]{0, 0, 0, 0, 0, 1, 1, 1, 1};
    public Track track = new Track(9);
    public boolean painted;
    public int[][] paint;

    public transient Identifier skin;
    public transient Entity entity;
    public transient Identifier paintId;
    public transient NativeImageBackedTexture paintTex;
    public transient boolean paintDirty;
    private transient ItemStack stack;
    private transient String stackId;
    public transient float ew = 0.6f, eh = 1.8f;
    private transient BlockState cached;
    private transient String cachedId;

    public boolean isPlayer() { return "player".equals(type); }
    public boolean isMob() { return "mob".equals(type); }
    public boolean isHead() { return "head".equals(type); }
    public boolean isText() { return "text".equals(type); }
    public boolean isItem() { return "item".equals(type); }
    public boolean isModel() { return "model".equals(type); }

    public ItemStack stack() {
        if (stack == null || !itemId.equals(stackId)) {
            Identifier id = Identifier.tryParse(itemId);
            stack = new ItemStack(id == null ? net.minecraft.item.Items.DIAMOND_SWORD : Registries.ITEM.get(id));
            stackId = itemId;
        }
        return stack;
    }

    /** Клиентский экземпляр моба (не добавляется в мир, только для рендера). */
    public Entity entity(World w) {
        if (entity == null || entity.getWorld() != w) {
            Identifier id = Identifier.tryParse(mobId);
            entity = null;
            if (id != null && Registries.ENTITY_TYPE.containsId(id)) {
                EntityType<?> et = Registries.ENTITY_TYPE.get(id);
                entity = et.create(w);
            }
            if (entity != null) { ew = entity.getWidth(); eh = entity.getHeight(); }
        }
        return entity;
    }

    public BlockState state() {
        if (cached == null || !blockId.equals(cachedId)) {
            Identifier id = Identifier.tryParse(blockId);
            Block b = id == null ? Blocks.STONE : Registries.BLOCK.get(id);
            cached = b.getDefaultState();
            cachedId = blockId;
        }
        return cached;
    }

    public Box box() {
        if (isModel()) {
            ModelStore.Model md = ModelStore.get(modelName);
            Box b = md == null ? null : md.bounds();
            if (b == null) return new Box(t[0] - 0.25, t[1], t[2] - 0.25, t[0] + 0.25, t[1] + 0.5, t[2] + 0.25);
            return new Box(t[0] + b.minX * t[5], t[1] + b.minY * t[6], t[2] + b.minZ * t[7],
                    t[0] + b.maxX * t[5], t[1] + b.maxY * t[6], t[2] + b.maxZ * t[7]);
        }
        if (isHead()) {
            return new Box(t[0] - 0.25 * t[5], t[1], t[2] - 0.25 * t[7], t[0] + 0.25 * t[5], t[1] + 0.5 * t[6], t[2] + 0.25 * t[7]);
        }
        if (isText()) {
            double w = ew * t[5] / 2, h = eh * t[6];
            return new Box(t[0] - w, t[1], t[2] - 0.05, t[0] + w, t[1] + h, t[2] + 0.05);
        }
        if (isItem()) {
            return new Box(t[0] - 0.5 * t[5], t[1], t[2] - 0.15 * t[7], t[0] + 0.5 * t[5], t[1] + t[6], t[2] + 0.15 * t[7]);
        }
        if (isMob()) {
            double w = ew * t[5] / 2, h = eh * t[6], d = ew * t[7] / 2;
            return new Box(t[0] - w, t[1], t[2] - d, t[0] + w, t[1] + h, t[2] + d);
        }
        if (isPlayer()) {
            double w = 0.6 * t[5] / 2, h = 1.8 * t[6], d = 0.6 * t[7] / 2;
            return new Box(t[0] - w, t[1], t[2] - d, t[0] + w, t[1] + h, t[2] + d);
        }
        return new Box(t[0] - t[5] / 2.0, t[1], t[2] - t[7] / 2.0, t[0] + t[5] / 2.0, t[1] + t[6], t[2] + t[7] / 2.0);
    }
}
