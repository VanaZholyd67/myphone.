package ua.myphone;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.message.MessageType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

public class Phone implements ClientModInitializer {
    enum App { HOME, CONTACTS, ACTIONS, CHAT, CALL, CAMERA, PHOTOS, MAP, WEATHER, CLOCK, FLAPPY, SETTINGS }

    static final int W = 100, H = 170;
    static final String[] NAMES = {"Контакти", "Чати", "FaceTime", "Камера", "Фото", "Мапа", "Погода", "Годинник", "Flappy", "Опції"};
    static final App[] APPS = {App.CONTACTS, App.CONTACTS, App.CONTACTS, App.CAMERA, App.PHOTOS, App.MAP, App.WEATHER, App.CLOCK, App.FLAPPY, App.SETTINGS};
    static final int[] COLORS = {0xFF9AA0A6, 0xFF34C759, 0xFF28A745, 0xFF444448, 0xFFEEEEEE, 0xFF5B8C3A, 0xFF3A8DDE, 0xFF111111, 0xFF70C5CE, 0xFF7A7A80};
    static List<java.nio.file.Path> photos = List.of();
    static int photo;
    static float birdY = 80, speed, pipeX = 100, gapY = 80;
    static int score;
    static boolean playing;
    static final Pattern[] PM = {
        Pattern.compile("^(\\w{3,16}) whispers to you: (.*)$"),
        Pattern.compile("^\\[(\\w{3,16}) -> (?:me|you|я)\\] (.*)$")
    };
    static final int MAP = 40;

    static boolean open, big;
    static App app = App.HOME;
    static int cursor, ticks;
    static String friend = "", toast = "";
    static long toastUntil;
    static final Map<String, List<String>> chats = new HashMap<>();
    static final int[] map = new int[MAP * MAP];
    static KeyBinding toggle, up, down, left, right, ok, back, zoom;

    static KeyBinding key(String id, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.myphone." + id, InputUtil.Type.KEYSYM, code, "category.myphone"));
    }

    @Override
    public void onInitializeClient() {
        toggle = key("toggle", GLFW.GLFW_KEY_J);
        up = key("up", GLFW.GLFW_KEY_UP);
        down = key("down", GLFW.GLFW_KEY_DOWN);
        ok = key("ok", GLFW.GLFW_KEY_ENTER);
        left = key("left", GLFW.GLFW_KEY_LEFT);
        right = key("right", GLFW.GLFW_KEY_RIGHT);
        back = key("back", GLFW.GLFW_KEY_BACKSPACE);
        zoom = key("big", GLFW.GLFW_KEY_K);
        WorldRenderEvents.END.register(context -> Media.afterWorld());
        ClientTickEvents.END_CLIENT_TICK.register(Phone::tick);
        HudRenderCallback.EVENT.register((ctx, counter) -> {
            if (isOpen()) Model.drawScreen();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { chats.clear(); Call.reset(); });

        // Returning false hides our hidden call signals from the chat.
        ClientReceiveMessageEvents.ALLOW_CHAT.register((msg, signed, sender, params, time) -> {
            String text = signed != null ? signed.getContent().getString() : msg.getString();
            boolean signal = text.startsWith(Call.MARK);
            if (params.type().matchesKey(MessageType.MSG_COMMAND_OUTGOING)) return !signal;
            if (sender != null && params.type().matchesKey(MessageType.MSG_COMMAND_INCOMING)) {
                receive(sender.getName(), text);
                return !signal;
            }
            return true;
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> {
            String line = msg.getString();
            for (Pattern p : PM) {
                Matcher m = p.matcher(line);
                if (m.find()) { receive(m.group(1), m.group(2)); break; }
            }
            return !line.contains(Call.MARK);
        });
    }

    public static boolean isOpen() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return open && mc.player != null && !mc.options.hudHidden;
    }

    static void notice(String text) { toast = text; toastUntil = System.currentTimeMillis() + 4000; }

    static void receive(String from, String text) {
        if (text.startsWith(Call.MARK)) { Call.receive(from, text.substring(Call.MARK.length())); return; }
        log(from, from + ": " + text);
        notice("Нове від " + from);
    }

    static void log(String with, String line) {
        List<String> list = chats.computeIfAbsent(with, k -> new ArrayList<>());
        list.add(line);
        if (list.size() > 50) list.remove(0);
    }

    static void send(String to, String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || text.isBlank()) return;
        mc.player.networkHandler.sendChatCommand("msg " + to + " " + text);
        log(to, "Я: " + text);
    }

    static List<String> contacts(MinecraftClient mc) {
        List<String> names = new ArrayList<>();
        for (var e : mc.getNetworkHandler().getPlayerList()) {
            String n = e.getProfile().getName();
            if (!n.equals(mc.player.getGameProfile().getName())) names.add(n);
        }
        Collections.sort(names);
        return names;
    }

    static List<String> items(MinecraftClient mc) {
        return switch (app) {
            case HOME -> List.of(NAMES);
            case CONTACTS -> contacts(mc);
            case ACTIONS -> List.of("Написати", "Відеодзвінок");
            case CAMERA -> List.of("Селфі", "Фото");
            case SETTINGS -> List.of(Voice.ready() ? "Голос: є" : "Голос: немає");
            case CALL -> !Call.caller.isEmpty() ? List.of("Прийняти", "Відхилити")
                : Call.connected ? List.of(Voice.muted() ? "Увімк. мікрофон" : "Вимк. мікрофон", "Завершити")
                : List.of("Скасувати");
            default -> List.of();
        };
    }

    static void go(App next) {
        app = next;
        cursor = 0;
        if (next == App.PHOTOS) { photos = Media.photos(); photo = 0; if (!photos.isEmpty()) Media.showPhoto(photos.get(0)); }
        if (next == App.FLAPPY) { birdY = 80; speed = 0; pipeX = 100; score = 0; playing = false; }
    }

    static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        Call.tick();
        while (toggle.wasPressed()) open = !open;
        if (!open) return;
        while (zoom.wasPressed()) big = !big;
        int dx = 0, dy = 0;
        while (left.wasPressed()) dx--;
        while (right.wasPressed()) dx++;
        while (up.wasPressed()) dy--;
        while (down.wasPressed()) dy++;
        List<String> list = items(mc);
        int n = Math.max(1, list.size());
        cursor = Math.floorMod(cursor + dx + dy * (app == App.HOME ? 3 : 1), n);
        if (app == App.PHOTOS && !photos.isEmpty() && dx + dy != 0) {
            photo = Math.floorMod(photo + dx + dy, photos.size());
            Media.showPhoto(photos.get(photo));
        }
        while (back.wasPressed()) {
            if (app == App.CALL && !Call.caller.isEmpty()) Call.hangUp();
            go(switch (app) {
                case CHAT -> App.ACTIONS;
                case ACTIONS -> App.CONTACTS;
                default -> App.HOME;
            });
        }
        while (ok.wasPressed()) select(mc);
        if (app == App.MAP && ticks++ % 10 == 0) scan(mc);
        if (app == App.FLAPPY && playing) flap();
    }

    static void flap() {
        speed += 0.5f;
        birdY += speed;
        pipeX -= 2;
        if (pipeX < -16) { pipeX = 100; gapY = 60 + (float) Math.random() * 70; score++; }
        boolean hit = pipeX < 30 && pipeX + 16 > 20 && (birdY < gapY - 25 || birdY + 8 > gapY + 25);
        if (hit || birdY < 30 || birdY > 160) { playing = false; notice("Рахунок: " + score); }
    }

    static void select(MinecraftClient mc) {
        List<String> list = items(mc);
        if (app == App.CHAT) { mc.setScreen(new TypeScreen(friend)); return; }
        if (app == App.FLAPPY) {
            if (!playing) go(App.FLAPPY);
            playing = true;
            speed = -4;
            return;
        }
        if (cursor >= list.size()) return;
        switch (app) {
            case HOME -> go(cursor == 2 && Call.active() ? App.CALL : APPS[cursor]);
            case CONTACTS -> { friend = list.get(cursor); go(App.ACTIONS); }
            case ACTIONS -> {
                if (cursor == 0) go(App.CHAT);
                else Call.dial(friend);
            }
            case CAMERA -> Media.takePhoto(cursor == 0);
            case CALL -> {
                if (!Call.caller.isEmpty()) {
                    if (cursor == 0) Call.accept(); else Call.hangUp();
                } else if (Call.connected && cursor == 0) Voice.toggleMute();
                else Call.hangUp();
            }
            default -> {}
        }
    }

    static void scan(MinecraftClient mc) {
        BlockPos p = mc.player.getBlockPos();
        for (int x = 0; x < MAP; x++) for (int z = 0; z < MAP; z++) {
            int wx = p.getX() + x - MAP / 2, wz = p.getZ() + z - MAP / 2;
            int y = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, wx, wz) - 1;
            BlockPos at = new BlockPos(wx, y, wz);
            map[x + z * MAP] = 0xFF000000 | mc.world.getBlockState(at).getMapColor(mc.world, at).color;
        }
    }

    /** "Video": a live 3D picture of the friend, available while the game has them loaded nearby. */
    static void drawFriend(DrawContext ctx, MinecraftClient mc) {
        var f = mc.world.getPlayers().stream()
            .filter(p -> p.getGameProfile().getName().equals(Call.peer)).findFirst().orElse(null);
        if (f == null) { ctx.drawCenteredTextWithShadow(mc.textRenderer, "Друг далеко", W / 2, 70, 0xFFFFFF); return; }
        float body = f.bodyYaw, yaw = f.getYaw(), pitch = f.getPitch(), head = f.headYaw, prev = f.prevHeadYaw;
        f.bodyYaw = f.headYaw = f.prevHeadYaw = 180;
        f.setYaw(180);
        f.setPitch(0);
        InventoryScreen.drawEntity(ctx, W / 2f, 115f, 75f, new Vector3f(0, f.getHeight() / 2f + 0.3f, 0),
            new Quaternionf().rotateZ((float) Math.PI), null, f);
        f.bodyYaw = body;
        f.headYaw = head;
        f.prevHeadYaw = prev;
        f.setYaw(yaw);
        f.setPitch(pitch);
    }

    static void drawUi(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var font = mc.textRenderer;
        ctx.fillGradient(0, 0, W, H, 0xFF2B4C7E, 0xFFD98E4A);
        ctx.drawText(font, LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), 5, 4, 0xFFFFFFFF, false);
        ctx.fill(80, 5, 94, 11, 0xFFFFFFFF);
        List<String> list = items(mc);

        if (app == App.HOME) {
            ItemStack[] icons = {new ItemStack(Items.PLAYER_HEAD), new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.ENDER_EYE),
                new ItemStack(Items.SPYGLASS), new ItemStack(Items.PAINTING), new ItemStack(Items.FILLED_MAP), new ItemStack(Items.SUNFLOWER),
                new ItemStack(Items.CLOCK), new ItemStack(Items.FEATHER), new ItemStack(Items.REDSTONE)};
            for (int i = 0; i < NAMES.length; i++) {
                int x = 7 + (i % 3) * 31, y = 18 + (i / 3) * 34;
                if (i == cursor) ctx.fill(x - 2, y - 2, x + 26, y + 26, 0xFFFFFFFF);
                ctx.fill(x, y, x + 24, y + 24, COLORS[i]);
                ctx.drawItem(icons[i], x + 4, y + 4);
            }
            ctx.drawCenteredTextWithShadow(font, NAMES[cursor], W / 2, 158, 0xFFFFFF);
        } else if (app == App.MAP) {
            for (int x = 0; x < MAP; x++) for (int z = 0; z < MAP; z++)
                ctx.fill(10 + x * 2, 34 + z * 2, 12 + x * 2, 36 + z * 2, map[x + z * MAP]);
            ctx.fill(49, 73, 53, 77, 0xFFFF3030);
            var p = mc.player.getBlockPos();
            ctx.drawText(font, p.getX() + " " + p.getY() + " " + p.getZ(), 7, 120, 0xFFFFFFFF, true);
        } else if (app == App.CHAT) {
            ctx.drawText(font, friend, 6, 18, 0xFF7FD4FF, true);
            List<String> lines = new ArrayList<>();
            for (String m : chats.getOrDefault(friend, List.of()))
                lines.addAll(font.getTextHandler().wrapLines(m, 88, net.minecraft.text.Style.EMPTY)
                    .stream().map(t -> t.getString()).toList());
            int from = Math.max(0, lines.size() - 11);
            for (int i = from; i < lines.size(); i++)
                ctx.drawText(font, lines.get(i), 6, 34 + (i - from) * 10, 0xFFFFFFFF, true);
            ctx.drawText(font, "Enter: писати", 7, 155, 0xFFEEEEEE, true);
        } else if (app == App.PHOTOS) {
            if (photos.isEmpty()) ctx.drawCenteredTextWithShadow(font, "Немає фото", W / 2, 80, 0xFFFFFF);
            else ctx.drawTexture(Media.PHOTO, 2, 55, 0f, 0f, 96, 54, 96, 54);
        } else if (app == App.WEATHER) {
            String sky = mc.world.isThundering() ? "Гроза" : mc.world.isRaining() ? "Дощ" : "Ясно";
            float temp = mc.world.getBiome(mc.player.getBlockPos()).value().getTemperature();
            ctx.drawCenteredTextWithShadow(font, sky, W / 2, 60, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(font, Math.round(temp * 25) + "°", W / 2, 76, 0xFFFFFF);
        } else if (app == App.CLOCK) {
            long t = (mc.world.getTimeOfDay() + 6000) % 24000;
            ctx.drawCenteredTextWithShadow(font, "У грі", W / 2, 60, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(font, String.format("%02d:%02d", t / 1000, (t % 1000) * 60 / 1000), W / 2, 74, 0xFFFFFF);
        } else if (app == App.FLAPPY) {
            ctx.fill(0, 30, W, 168, 0xFF70C5CE);
            ctx.fill((int) pipeX, 30, (int) pipeX + 16, (int) gapY - 25, 0xFF4CAF50);
            ctx.fill((int) pipeX, (int) gapY + 25, (int) pipeX + 16, 168, 0xFF4CAF50);
            ctx.fill(20, (int) birdY, 30, (int) birdY + 8, 0xFFFFD83D);
            ctx.drawText(font, "Enter  " + score, 6, 18, 0xFFFFFFFF, true);
        } else {
            boolean call = app == App.CALL;
            if (call && Call.connected) drawFriend(ctx, mc);
            String title = !call ? (app == App.ACTIONS ? friend : "")
                : !Call.caller.isEmpty() ? Call.caller + " дзвонить"
                : !Call.dialing.isEmpty() ? "Дзвоню " + Call.dialing : Call.peer;
            ctx.drawText(font, font.trimToWidth(title, 90), 6, 18, 0xFFFFFFFF, true);
            if (call && Call.connected) {
                long sec = (System.currentTimeMillis() - Call.since) / 1000;
                ctx.drawText(font, String.format("%d:%02d", sec / 60, sec % 60), 6, 30, 0xFFFFFFFF, true);
            }
            int from = Math.max(0, cursor - 7);
            int top = call ? 120 : 44;
            for (int i = from; i < Math.min(list.size(), from + 8); i++) {
                int y = top + (i - from) * 14;
                ctx.fill(4, y - 3, W - 4, y + 10, i == cursor ? 0xFF2E7D4F : 0xAA000000);
                ctx.drawText(font, font.trimToWidth(list.get(i), 88), 7, y, 0xFFFFFFFF, false);
            }
        }
        if (System.currentTimeMillis() < toastUntil) {
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 300);
            ctx.fill(2, 14, W - 2, 27, 0xEE000000);
            ctx.drawText(font, font.trimToWidth(toast, 92), 5, 17, 0xFFFFE060, false);
            ctx.getMatrices().pop();
        }
    }
}
