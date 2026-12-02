package com.animstudio;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public final class StudioRenderer {
    private static PlayerEntityModel<AbstractClientPlayerEntity> wide, slim;

    private static PlayerEntityModel<AbstractClientPlayerEntity> model(MinecraftClient mc, boolean s) {
        if (wide == null) {
            wide = new PlayerEntityModel<>(mc.getEntityModelLoader().getModelPart(EntityModelLayers.PLAYER), false);
            slim = new PlayerEntityModel<>(mc.getEntityModelLoader().getModelPart(EntityModelLayers.PLAYER_SLIM), true);
        }
        return s ? slim : wide;
    }

    // грани: низ, верх, север, юг, запад, восток; 4 вершины по кругу (x,y,z) + нормаль
    private static final float[][] FACES = {
            {0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1, 0, -1, 0},
            {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0},
            {1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, -1},
            {0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 0, 1},
            {0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, -1, 0, 0},
            {1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 0, 0}};
    private static final float[][] UV = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

    private static void drawPainted(MatrixStack m, VertexConsumerProvider vc, StudioObject o, int light, float alpha) {
        Paint.ensure(o);
        VertexConsumer vb = vc.getBuffer(RenderLayer.getEntityTranslucentCull(o.paintId));
        org.joml.Matrix4f pm = m.peek().getPositionMatrix();
        org.joml.Matrix3f nm = m.peek().getNormalMatrix();
        for (int f = 0; f < 6; f++) {
            float[] c = FACES[f];
            for (int k = 0; k < 4; k++) {
                vb.vertex(pm, c[k * 3], c[k * 3 + 1], c[k * 3 + 2]).color(1f, 1f, 1f, alpha)
                        .texture((f + UV[k][0]) / 6f, UV[k][1]).overlay(OverlayTexture.DEFAULT_UV).light(light)
                        .normal(nm, c[12], c[13], c[14]).next();
            }
        }
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        VertexConsumerProvider vc = ctx.consumers();
        if (mc.world == null || vc == null) return;
        MatrixStack m = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();

        for (StudioObject o : Studio.objects) renderObj(mc, o, m, vc, cam, ctx.tickDelta(), -1, 1f, ctx);

        if (!Studio.active) return;
        VertexConsumer lines = vc.getBuffer(RenderLayer.getLines());
        if (Studio.selected != null) {
            Box b = Studio.selected.box().offset(-cam.x, -cam.y, -cam.z).expand(0.01);
            WorldRenderer.drawBox(m, lines, b, 1f, 0.9f, 0.1f, 1f);
        }
        if (Studio.pos1 != null) {
            Box b = new Box(Studio.pos1).offset(-cam.x, -cam.y, -cam.z).expand(0.005);
            WorldRenderer.drawBox(m, lines, b, 0.2f, 1f, 0.2f, 1f);
        }
        if (Studio.pos2 != null) {
            Box b = new Box(Studio.pos2).offset(-cam.x, -cam.y, -cam.z).expand(0.005);
            WorldRenderer.drawBox(m, lines, b, 1f, 0.3f, 0.3f, 1f);
        }
        if (Studio.pos1 != null && Studio.pos2 != null) {
            BlockPos a = Studio.pos1, c = Studio.pos2;
            Box b = new Box(Math.min(a.getX(), c.getX()), Math.min(a.getY(), c.getY()), Math.min(a.getZ(), c.getZ()),
                    Math.max(a.getX(), c.getX()) + 1, Math.max(a.getY(), c.getY()) + 1, Math.max(a.getZ(), c.getZ()) + 1)
                    .offset(-cam.x, -cam.y, -cam.z);
            WorldRenderer.drawBox(m, lines, b, 0.3f, 0.7f, 1f, 1f);
        }
    }

    /** Рисует один объект. Для частей модели base = ноль, light и parentAlpha берутся от модели. */
    private static void renderObj(MinecraftClient mc, StudioObject o, MatrixStack m, VertexConsumerProvider vc, Vec3d base,
                                  float tickDelta, int lightIn, float parentAlpha, WorldRenderContext ctx) {
        float[] t = o.t;
        float alpha = net.minecraft.util.math.MathHelper.clamp(t[8], 0f, 1f) * parentAlpha;
        if (alpha < 0.02f) return;
        int light = lightIn >= 0 ? lightIn
                : WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(t[0], t[1] + 0.5, t[2]));
        m.push();
        m.translate(t[0] - base.x, t[1] - base.y, t[2] - base.z);
            if (o.isMob()) {
                Entity e = o.entity(mc.world);
                if (e != null) {
                    e.setYaw(t[3]); e.prevYaw = t[3];
                    e.setPitch(t[4]); e.prevPitch = t[4];
                    if (e instanceof LivingEntity le) {
                        le.bodyYaw = t[3]; le.prevBodyYaw = t[3];
                        le.headYaw = t[3]; le.prevHeadYaw = t[3];
                    }
                    m.scale(t[5], t[6], t[7]);
                    mc.getEntityRenderDispatcher().render(e, 0, 0, 0, t[3], tickDelta, m, vc, light);
                }
            } else if (o.isText()) {
                TextRenderer tr = mc.textRenderer;
                String s = o.text;
                int w = tr.getWidth(s);
                o.ew = Math.max(0.1f, w * 0.025f);
                o.eh = 0.225f;
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t[3]));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[4]));
                m.scale(t[5], t[6], t[7]);
                m.translate(0, 0.225, 0);
                m.scale(-0.025f, -0.025f, 0.025f);
                for (int side = 0; side < 2; side++) {
                    m.push();
                    if (side == 1) m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));
                    tr.draw(s, -w / 2f, 0f, o.textColor | (Math.round(alpha * 255) << 24), false, m.peek().getPositionMatrix(), vc,
                            TextRenderer.TextLayerType.NORMAL, 0, light);
                    m.pop();
                }
            } else if (o.isItem()) {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t[3]));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[4]));
                m.scale(t[5], t[6], t[7]);
                m.translate(0, 0.5, 0);
                mc.getItemRenderer().renderItem(o.stack(), ModelTransformationMode.FIXED, light,
                        OverlayTexture.DEFAULT_UV, m, alpha < 0.999f ? new AlphaConsumers.Provider(vc, alpha) : vc, mc.world, 0);
            } else if (o.isHead()) {
                PlayerEntityModel<AbstractClientPlayerEntity> pm = model(mc, false);
                pm.head.visible = true;
                pm.hat.visible = true;
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - t[3]));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[4]));
                m.scale(t[5], t[6], t[7]);
                m.scale(-1f, -1f, 1f);
                var htex = o.skin != null ? o.skin : net.minecraft.client.util.DefaultSkinHelper.getTexture();
                VertexConsumer hb = vc.getBuffer(RenderLayer.getEntityTranslucent(htex));
                pm.head.render(m, hb, light, OverlayTexture.DEFAULT_UV, 1f, 1f, 1f, alpha);
                pm.hat.render(m, hb, light, OverlayTexture.DEFAULT_UV, 1f, 1f, 1f, alpha);
            } else if (o.isPlayer()) {
                PlayerEntityModel<AbstractClientPlayerEntity> pm = model(mc, o.slim);
                pm.setVisible(true);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - t[3]));
                m.scale(t[5], t[6], t[7]);
                m.scale(-1f, -1f, 1f);
                m.scale(0.9375f, 0.9375f, 0.9375f);
                m.translate(0, -1.501, 0);
                var tex = o.skin != null ? o.skin : net.minecraft.client.util.DefaultSkinHelper.getTexture();
                pm.render(m, vc.getBuffer(RenderLayer.getEntityTranslucent(tex)), light, OverlayTexture.DEFAULT_UV, 1f, 1f, 1f, alpha);
            } else if (o.isModel()) {
                ModelStore.Model md = ModelStore.get(o.modelName);
                if (md != null) {
                    m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t[3]));
                    m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[4]));
                    m.scale(t[5], t[6], t[7]);
                    for (StudioObject part : md.parts) renderObj(mc, part, m, vc, Vec3d.ZERO, tickDelta, light, alpha, ctx);
                }
            } else {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t[3]));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[4]));
                m.scale(t[5], t[6], t[7]);
                m.translate(-0.5, 0, -0.5);
                if (o.painted && o.paint != null) drawPainted(m, vc, o, light, alpha);
                else if (alpha < 0.999f)
                    mc.getBlockRenderManager().renderBlockAsEntity(o.state(), m, new AlphaConsumers.Provider(vc, alpha), light, OverlayTexture.DEFAULT_UV);
                else
                    mc.getBlockRenderManager().renderBlockAsEntity(o.state(), m, vc, light, OverlayTexture.DEFAULT_UV);
            }
        m.pop();
    }
}
