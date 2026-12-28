package ua.myphone;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.message.MessageType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

public class Phone implements ClientModInitializer {
    enum App { HOME, CONTACTS, ACTIONS, CHAT, VIDEO, MAP }

    static final String[] HOME = {"Контакти", "Міні-мапа"};
    static final String[] ACTIONS = {"Написати", "Покликати в дзвінок", "Відео"};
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
    static KeyBinding toggle, up, down, ok, back, zoom;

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
        back = key("back", GLFW.GLFW_KEY_LEFT);
        zoom = key("big", GLFW.GLFW_KEY_RIGHT);
        ClientTickEvents.END_CLIENT_TICK.register(Phone::tick);
        HudRenderCallback.EVENT.register((ctx, counter) -> render(ctx));
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> chats.clear());

        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> {
            if (sender != null && params.type().matchesKey(MessageType.MSG_COMMAND_INCOMING))
                receive(sender.getName(), signed != null ? signed.getContent().getString() : msg.getString());
        });
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            for (Pattern p : PM) {
                Matcher m = p.matcher(msg.getString());
                if (m.find()) { receive(m.group(1), m.group(2)); return; }
            }
        });
    }

    static void receive(String from, String text) {
        log(from, from + ": " + text);
        toast = "Нове від " + from;
        toastUntil = System.currentTimeMillis() + 4000;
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
            case HOME -> List.of(HOME);
            case CONTACTS -> contacts(mc);
            case ACTIONS -> List.of(ACTIONS);
            default -> List.of();
        };
    }

    static void go(App next) { app = next; cursor = 0; }

    static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        while (toggle.wasPressed()) open = !open;
        if (!open) return;
        while (zoom.wasPressed()) big = !big;
        List<String> list = items(mc);
        int n = Math.max(1, list.size());
        while (up.wasPressed()) cursor = Math.floorMod(cursor - 1, n);
        while (down.wasPressed()) cursor = (cursor + 1) % n;
        if (cursor >= n) cursor = 0;
        while (back.wasPressed()) {
            go(switch (app) {
                case CHAT, VIDEO -> App.ACTIONS;
                case ACTIONS -> App.CONTACTS;
                default -> App.HOME;
            });
        }
        while (ok.wasPressed()) select(mc);
        if (app == App.MAP && ticks++ % 10 == 0) scan(mc);
    }

    static void select(MinecraftClient mc) {
        List<String> list = items(mc);
        if (app == App.CHAT) { mc.setScreen(new TypeScreen(friend)); return; }
        if (cursor >= list.size()) return;
        switch (app) {
            case HOME -> go(cursor == 0 ? App.CONTACTS : App.MAP);
            case CONTACTS -> { friend = list.get(cursor); go(App.ACTIONS); }
            case ACTIONS -> {
                if (cursor == 0) go(App.CHAT);
                else if (cursor == 1) { send(friend, "Дзвоню! Зайди в мою групу Simple Voice Chat"); go(App.CHAT); }
                else go(App.VIDEO);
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

    static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!open || mc.player == null || mc.options.hudHidden) return;
        int w = 100, h = 170;
        float s = big ? 1.4f : 0.8f;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(8, ctx.getScaledWindowHeight() - h * s - 8, 0);
        ctx.getMatrices().scale(s, s, 1);
        ctx.fill(0, 0, w, h, 0xFF4A0D12);
        ctx.fill(3, 3, w - 3, h - 3, 0xF0181C28);
        var font = mc.textRenderer;
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        ctx.drawText(font, time, 7, 7, 0xFFFFFFFF, false);
        String title = switch (app) {
            case HOME -> "Головна";
            case CONTACTS -> "Контакти";
            case MAP -> "Мапа";
            default -> friend;
        };
        ctx.drawText(font, font.trimToWidth(title, 88), 7, 20, 0xFF7FD4FF, false);

        if (app == App.MAP) {
            for (int x = 0; x < MAP; x++) for (int z = 0; z < MAP; z++)
                ctx.fill(10 + x * 2, 34 + z * 2, 12 + x * 2, 36 + z * 2, map[x + z * MAP]);
            ctx.fill(49, 73, 53, 77, 0xFFFF3030);
            BlockPos p = mc.player.getBlockPos();
            ctx.drawText(font, p.getX() + " " + p.getY() + " " + p.getZ(), 7, 120, 0xFFFFFFFF, false);
        } else if (app == App.CHAT) {
            List<String> lines = new ArrayList<>();
            for (String m : chats.getOrDefault(friend, List.of()))
                lines.addAll(font.getTextHandler().wrapLines(m, 88, net.minecraft.text.Style.EMPTY)
                    .stream().map(t -> t.getString()).toList());
            int from = Math.max(0, lines.size() - 11);
            for (int i = from; i < lines.size(); i++)
                ctx.drawText(font, lines.get(i), 6, 34 + (i - from) * 10, 0xFFFFFFFF, false);
            ctx.drawText(font, "Enter: писати", 7, 153, 0xFF999999, false);
        } else if (app == App.VIDEO) {
            PlayerEntity target = null;
            for (PlayerEntity p : mc.world.getPlayers())
                if (p.getGameProfile().getName().equals(friend)) target = p;
            if (target == null) ctx.drawText(font, "Немає сигналу", 12, 80, 0xFFFF6060, false);
            else {
                // drawEntity clips in screen space, so convert phone coordinates
                int top = (int) (ctx.getScaledWindowHeight() - h * s - 8);
                ctx.getMatrices().pop();
                InventoryScreen.drawEntity(ctx, 8 + (int) (5 * s), top + (int) (32 * s),
                    8 + (int) (95 * s), top + (int) (160 * s), (int) (50 * s), 0.0625f,
                    8 + 50 * s, top + 90 * s, target);
                return;
            }
        } else {
            List<String> list = items(mc);
            int from = Math.max(0, cursor - 8);
            for (int i = from; i < Math.min(list.size(), from + 9); i++) {
                int y = 34 + (i - from) * 14;
                if (i == cursor) ctx.fill(5, y - 2, w - 5, y + 11, 0xFF2E7D4F);
                ctx.drawText(font, font.trimToWidth(list.get(i), 86), 7, y, 0xFFFFFFFF, false);
            }
        }
        if (System.currentTimeMillis() < toastUntil)
            ctx.drawText(font, font.trimToWidth(toast, 90), 6, 140, 0xFFFFE060, true);
        ctx.getMatrices().pop();
    }
}
