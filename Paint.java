package com.animstudio;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/** Рисуемая текстура блока: 6 граней по 16x16, порядок: низ, верх, север, юг, запад, восток. */
public final class Paint {
    public static final Direction[] DIRS = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static int swapRB(int c) { return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16); }

    public static void ensure(StudioObject o) {
        if (o.paint == null) o.paint = new int[6][256];
        if (o.paintTex == null) {
            o.paintTex = new NativeImageBackedTexture(new NativeImage(96, 16, true));
            o.paintId = MinecraftClient.getInstance().getTextureManager().registerDynamicTexture("animstudio_paint", o.paintTex);
            o.paintDirty = true;
        }
        if (o.paintDirty) upload(o);
    }

    public static void upload(StudioObject o) {
        NativeImage img = o.paintTex.getImage();
        if (img == null) return;
        for (int f = 0; f < 6; f++)
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    img.setColor(f * 16 + x, y, swapRB(o.paint[f][y * 16 + x]));
        o.paintTex.upload();
        o.paintDirty = false;
    }

    /** Копирует настоящие текстуры граней блока в редактор. */
    public static void initFromBlock(StudioObject o) {
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockState st = o.state();
        BakedModel model = mc.getBlockRenderManager().getModel(st);
        o.paint = new int[6][256];
        for (int f = 0; f < 6; f++) {
            int[] px = null;
            try {
                List<BakedQuad> qs = model.getQuads(st, DIRS[f], Random.create(42L));
                Sprite sp = qs.isEmpty() ? model.getParticleSprite() : qs.get(0).getSprite();
                px = readSprite(mc, sp);
            } catch (Exception ignored) {}
            if (px == null) { px = new int[256]; java.util.Arrays.fill(px, 0xFF888888); }
            o.paint[f] = px;
        }
        o.paintDirty = true;
        if (o.paintTex != null) upload(o);
    }

    private static int[] readSprite(MinecraftClient mc, Sprite sp) throws Exception {
        Identifier id = sp.getContents().getId();
        Identifier res = new Identifier(id.getNamespace(), "textures/" + id.getPath() + ".png");
        Optional<Resource> r = mc.getResourceManager().getResource(res);
        if (r.isEmpty()) return null;
        try (InputStream in = r.get().getInputStream()) {
            NativeImage img = NativeImage.read(in);
            int w = Math.min(img.getWidth(), img.getHeight());
            int[] out = new int[256];
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    out[y * 16 + x] = swapRB(img.getColor(x * w / 16, y * w / 16));
            img.close();
            return out;
        }
    }
}
