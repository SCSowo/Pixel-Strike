package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Random;

/** World-space C4 light. One depth-tested additive pass, without a screen texture or post chain. */
final class BlastRenderer {
    private static final int RED = 0xff240c, ORANGE = 0xff6518, GOLD = 0xffb64b, HOT = 0xfff4d2;
    private static final int SIDES = 128;
    private static final float[] COS = new float[SIDES + 1], SIN = new float[SIDES + 1];
    private static final Jet[] JETS = new Jet[64];

    static {
        for (int i = 0; i <= SIDES; i++) {
            double a = i * 2 * Math.PI / SIDES;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
        // Stable trajectories at every frame rate. A few heavy plumes among the thin streaks.
        var random = new Random(0xc4);
        for (int i = 0; i < JETS.length; i++) {
            boolean heavy = i % 5 == 0;
            double angle = (i + random.nextDouble()) * 2 * Math.PI / JETS.length;
            double reach = .42 + random.nextDouble() * .94;
            JETS[i] = new Jet(Math.cos(angle) * reach, .15 + random.nextDouble() * 1.03,
                    Math.sin(angle) * reach, random.nextFloat() * 2, 11 + random.nextFloat() * 13,
                    heavy ? .14f : .022f + random.nextFloat() * .035f);
        }
    }

    private BlastRenderer() {}

    static void draw(Matrix4f view, Camera camera, List<ClientFx.Fx> effects, long now, float partial) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (var fx : effects) emit(out, view, camera.rotation(), camera.getPosition(), fx, now, partial);
            BufferUploader.drawWithShader(out.end());
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }

    static void emit(VertexConsumer out, Matrix4f view, Quaternionf rotation, Vec3 eye,
                     ClientFx.Fx fx, long now, float partial) {
        float age = now - fx.start + partial;
        if (age < 0 || age >= fx.life) return;
        Vec3 delta = fx.pos.subtract(eye);
        Matrix4f local = new Matrix4f(view).translate((float) delta.x, (float) delta.y, (float) delta.z);

        // The low crest follows the same clock as GlassRules.arrival, even on a very large map.
        float progress = fx.progress(now, partial);
        float radius = fx.visualRadius * progress;
        float light = Math.min(1, (1 - progress) * 4) / (1 + .018f * radius);
        wave(out, local, radius, -.32f, 1 + Math.min(2, radius * .02f), light);

        // Everything at the origin runs on its own short clock, independent of the furthest viewer.
        if (age >= 26) return;
        float reach = Math.min(8, fx.damageRadius);
        if (age < 14) {
            float kick = 1 - (float) Math.exp(-age * .43f);
            wave(out, local, reach * kick, .12f + .15f * age, .65f, 1 - age / 14);
        }
        for (Jet jet : JETS) jet.draw(out, local, delta, reach, age);
        if (age < 19) core(out, local, rotation, age, (float) delta.length());
    }

    private static void core(VertexConsumer out, Matrix4f local, Quaternionf rotation, float age, float distance) {
        float heat = 1 - age / 19;
        float size = (.3f + 1.3f * (1 - (float) Math.exp(-age * 1.35f))) * heat;
        // Limit the eye-facing flare when a spectator flies straight through the origin.
        float strength = heat * Math.min(1, distance / 5);
        var face = new Matrix4f(local).translate(0, age * .09f, 0).rotate(rotation);
        glow(out, face, 5.4f * size, 4.6f * size, RED, .34f * strength);
        glow(out, face, 2.7f * size, 2.4f * size, ORANGE, .76f * strength);
        glow(out, face, 1.65f * size, 1.55f * size, GOLD, strength);
        glow(out, face, size, size, HOT, strength);
        if (age < 9) {
            float flash = strength * (1 - age / 9);
            glow(out, face, 8 * size, .36f * size, ORANGE, flash);
            glow(out, face, 7 * size, .065f * size, HOT, flash);
            glow(out, face, .26f * size, 6 * size, GOLD, flash);
            glow(out, face, .045f * size, 5 * size, HOT, flash);
        }
    }

    // A fan of paired triangles. A zero-alpha rim keeps even the long diffraction spikes soft.
    private static void glow(VertexConsumer out, Matrix4f m, float w, float h, int rgb, float alpha) {
        for (int i = 0; i < SIDES; i += 8) {
            vertex(out, m, 0, 0, 0, rgb, alpha);
            for (int j = i; j <= i + 8; j += 4) vertex(out, m, w * COS[j], h * SIN[j], 0, rgb, 0);
        }
    }

    // Cross section from trailing red light up to a narrow white lip and down its leading edge.
    private static void wave(VertexConsumer out, Matrix4f m, float r, float y, float width, float light) {
        if (r < .04f) return;
        width = Math.min(r * .45f, width);
        band(out, m, r - 2 * width, y, RED, 0, r - .28f * width, y, RED, .64f * light);
        band(out, m, r - .28f * width, y, RED, .64f * light, r, y + .14f * width, HOT, light);
        band(out, m, r, y + .14f * width, HOT, light, r + .09f * width, y, GOLD, .9f * light);
        band(out, m, r + .09f * width, y, GOLD, .9f * light, r + .45f * width, y, ORANGE, 0);
        band(out, m, r, y, ORANGE, .48f * light, r - .43f * width, y + .87f * width, RED, 0);
    }

    private static void band(VertexConsumer out, Matrix4f m, float a, float ay, int ca, float aa,
                             float b, float by, int cb, float ab) {
        for (int i = 0; i < SIDES; i++) {
            vertex(out, m, a * COS[i], ay, a * SIN[i], ca, aa);
            vertex(out, m, b * COS[i], by, b * SIN[i], cb, ab);
            vertex(out, m, b * COS[i + 1], by, b * SIN[i + 1], cb, ab);
            vertex(out, m, a * COS[i + 1], ay, a * SIN[i + 1], ca, aa);
        }
    }

    private record Jet(double x, double lift, double z, float delay, float life, float width) {
        private Vec3 point(float t, float reach) {
            double travel = reach * (1 - Math.exp(-t * .23));
            return new Vec3(x * travel, lift * travel - .016 * t * t, z * travel);
        }

        void draw(VertexConsumer out, Matrix4f m, Vec3 delta, float reach, float age) {
            float t = age - delay;
            if (t <= 0 || t >= life) return;
            Vec3 tip = point(t, reach);
            if (tip.y < -.5) return;
            Vec3 tail = point(Math.max(0, t - 2.4f), reach);
            Vec3 side = tip.add(delta).cross(tip.subtract(tail)).normalize();
            float heat = 1 - t / life;
            Vec3 point = tip.lerp(tail, -.12);
            streak(out, m, tail, tip, point, side.scale(width * 3.4 * heat), ORANGE, heat * .65f);
            streak(out, m, tail, tip, point, side.scale(width * heat), HOT, heat);
        }
    }

    // Two pairs of triangles share the hot spot. Fade across the streak as well as along it.
    private static void streak(VertexConsumer out, Matrix4f m, Vec3 tail, Vec3 tip, Vec3 point,
                               Vec3 side, int color, float alpha) {
        Vec3 a = tip.subtract(side), b = tip.add(side);
        vertex(out, m, tail, RED, 0);
        vertex(out, m, a, ORANGE, 0);
        vertex(out, m, tip, color, alpha);
        vertex(out, m, b, ORANGE, 0);
        vertex(out, m, point, GOLD, 0);
        vertex(out, m, a, ORANGE, 0);
        vertex(out, m, tip, color, alpha);
        vertex(out, m, b, ORANGE, 0);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 p, int rgb, float alpha) {
        vertex(out, m, (float) p.x, (float) p.y, (float) p.z, rgb, alpha);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int rgb, float alpha) {
        out.vertex(m, x, y, z).color(rgb | (Math.round(alpha * 255) << 24)).endVertex();
    }
}
