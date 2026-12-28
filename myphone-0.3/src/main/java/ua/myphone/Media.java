package ua.myphone;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.Identifier;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Camera and the photo gallery. */
public class Media {
    static final Identifier PHOTO = Identifier.of("myphone", "photo");
    private static int countdown;
    private static Perspective before;

    static Path folder() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("screenshots/myphone");
    }

    static void takePhoto(boolean selfie) {
        if (countdown > 0) return;
        var options = MinecraftClient.getInstance().options;
        before = options.getPerspective();
        if (selfie) options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        countdown = 4;
    }

    /** Runs after the world is drawn and before the hand and HUD, so the phone is never in the shot. */
    static void afterWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (countdown > 0 && --countdown == 0) {
            try (NativeImage shot = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
                Files.createDirectories(folder());
                shot.writeTo(folder().resolve(System.currentTimeMillis() + ".png"));
                Phone.notice("Фото збережено");
            } catch (IOException e) { Phone.notice("Фото не збережено"); }
            mc.options.setPerspective(before);
        }
    }

    static List<Path> photos() {
        try (var files = Files.list(folder())) {
            return files.filter(p -> p.toString().endsWith(".png")).sorted(Comparator.reverseOrder()).toList();
        } catch (IOException e) { return List.of(); }
    }

    static void showPhoto(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MinecraftClient.getInstance().getTextureManager()
                .registerTexture(PHOTO, new NativeImageBackedTexture(NativeImage.read(in)));
        } catch (IOException e) { Phone.notice("Не відкрилося"); }
    }
}
