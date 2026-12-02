package com.animstudio;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

/** Делает блоки и предметы полупрозрачными: все слои заменяются на translucent и альфа множится. */
public final class AlphaConsumers {
    public static final class Provider implements VertexConsumerProvider {
        private final VertexConsumerProvider base;
        private final float alpha;

        public Provider(VertexConsumerProvider base, float alpha) { this.base = base; this.alpha = alpha; }

        @Override
        public VertexConsumer getBuffer(RenderLayer layer) {
            return new Alpha(base.getBuffer(TexturedRenderLayers.getEntityTranslucentCull()), alpha);
        }
    }

    static final class Alpha implements VertexConsumer {
        private final VertexConsumer d;
        private final float a;

        Alpha(VertexConsumer d, float a) { this.d = d; this.a = a; }

        @Override public VertexConsumer vertex(double x, double y, double z) { d.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int al) { d.color(r, g, b, Math.round(al * a)); return this; }
        @Override public VertexConsumer texture(float u, float v) { d.texture(u, v); return this; }
        @Override public VertexConsumer overlay(int u, int v) { d.overlay(u, v); return this; }
        @Override public VertexConsumer light(int u, int v) { d.light(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { d.normal(x, y, z); return this; }
        @Override public void next() { d.next(); }
        @Override public void fixedColor(int r, int g, int b, int al) { d.fixedColor(r, g, b, al); }
        @Override public void unfixColor() { d.unfixColor(); }
    }
}
