package ua.myphone;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/** The 3D phone in the left hand. Its screen is the UI drawn into an off-screen buffer. */
public class Model {
    private static Framebuffer screen;

    static void drawScreen() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (screen == null) screen = new SimpleFramebuffer(Phone.W * 3, Phone.H * 3, true, MinecraftClient.IS_SYSTEM_MAC);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        screen.setClearColor(0, 0, 0, 1);
        screen.clear(MinecraftClient.IS_SYSTEM_MAC);
        screen.beginWrite(true);
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, Phone.W, Phone.H, 0, 1000, 21000), VertexSorter.BY_Z);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        view.translate(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        DrawContext ctx = new DrawContext(mc, mc.getBufferBuilders().getEntityVertexConsumers());
        Phone.drawUi(ctx);
        ctx.draw();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(oldProjection, VertexSorter.BY_Z);
        mc.getFramebuffer().beginWrite(true);
    }

    public static void render(MatrixStack m) {
        if (screen == null) return;
        m.push();
        if (Phone.big) { m.translate(-0.22f, -0.04f, -0.65f); m.scale(1.4f, 1.4f, 1.4f); }
        else m.translate(-0.52f, -0.24f, -0.75f);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(Phone.big ? 8 : 18));
        Matrix4f matrix = m.peek().getPositionMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        box(b, matrix, -0.13f, -0.22f, -0.022f, 0.13f, 0.22f, -0.002f, 0xFF5A1016);   // body
        box(b, matrix, 0.13f, 0.06f, -0.018f, 0.137f, 0.12f, -0.006f, 0xFF3A0A0E);    // side button
        box(b, matrix, -0.11f, 0.13f, -0.032f, -0.03f, 0.20f, -0.022f, 0xFF202024);   // camera bump
        box(b, matrix, -0.165f, -0.20f, -0.03f, -0.12f, -0.02f, 0.02f, 0xFFC68E6F);   // fingers
        box(b, matrix, 0.09f, -0.23f, -0.03f, 0.15f, -0.12f, 0.02f, 0xFFB98265);      // thumb
        box(b, matrix, -0.17f, -0.34f, -0.08f, 0.03f, -0.20f, -0.025f, 0xFFC68E6F);   // palm
        box(b, matrix, -0.19f, -0.75f, -0.10f, -0.03f, -0.33f, -0.03f, 0xFFB98265);   // arm
        BufferRenderer.drawWithGlobalProgram(b.end());

        RenderSystem.setShaderTexture(0, screen.getColorAttachment());
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        b.vertex(matrix, -0.12f, -0.21f, 0).texture(0, 0);
        b.vertex(matrix, 0.12f, -0.21f, 0).texture(1, 0);
        b.vertex(matrix, 0.12f, 0.21f, 0).texture(1, 1);
        b.vertex(matrix, -0.12f, 0.21f, 0).texture(0, 1);
        BufferRenderer.drawWithGlobalProgram(b.end());
        RenderSystem.enableCull();
        m.pop();
    }

    private static void box(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, int c) {
        float[][] v = {{x1,y1,z1},{x2,y1,z1},{x2,y2,z1},{x1,y2,z1},{x1,y1,z2},{x2,y1,z2},{x2,y2,z2},{x1,y2,z2}};
        int[][] faces = {{4,5,6,7},{1,0,3,2},{5,1,2,6},{0,4,7,3},{7,6,2,3},{0,1,5,4}};
        float[] shade = {1f, 0.6f, 0.75f, 0.75f, 0.9f, 0.5f};
        for (int f = 0; f < 6; f++) {
            int color = 0xFF000000 | (int) (((c >> 16) & 255) * shade[f]) << 16
                | (int) (((c >> 8) & 255) * shade[f]) << 8 | (int) ((c & 255) * shade[f]);
            for (int i : faces[f]) b.vertex(m, v[i][0], v[i][1], v[i][2]).color(color);
        }
    }
}
