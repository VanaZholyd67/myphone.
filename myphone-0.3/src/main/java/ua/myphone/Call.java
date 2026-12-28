package ua.myphone;

import net.minecraft.client.MinecraftClient;

import java.util.UUID;

/** Call signalling through private messages; the voice itself goes through Simple Voice Chat. */
final class Call {
    static final String MARK = "~mp1~";
    static String caller = "", dialing = "", peer = "";
    static long since;
    static boolean connected;
    private static String groupName, password;
    private static UUID group;
    private static boolean creator, joinSent;
    private static long deadline;

    static boolean active() { return !(caller + dialing + peer).isEmpty(); }

    static void signal(String to, String body) {
        var player = MinecraftClient.getInstance().player;
        if (player != null) player.networkHandler.sendChatCommand("msg " + to + " " + MARK + body);
    }

    static void dial(String friend) {
        if (!Voice.ready()) { Phone.notice("Voice chat не підключений"); return; }
        if (active()) { Phone.notice("Спочатку заверши дзвінок"); return; }
        dialing = friend;
        deadline = System.currentTimeMillis() + 30000;
        signal(friend, "call");
        Phone.go(Phone.App.CALL);
    }

    static void accept() {
        if (!Voice.ready()) { Phone.notice("Voice chat не підключений"); return; }
        peer = caller;
        caller = "";
        groupName = "phone-" + random(6);
        password = random(12);
        creator = true;
        deadline = System.currentTimeMillis() + 10000;
        Voice.create(groupName, password);
    }

    static void receive(String from, String body) {
        String[] p = body.trim().split(":");
        if (p[0].equals("call")) {
            if (active()) { signal(from, "end"); return; }
            caller = from;
            deadline = System.currentTimeMillis() + 30000;
            Phone.open = true;
            Phone.go(Phone.App.CALL);
        } else if (p[0].equals("ok") && p.length == 3 && from.equals(dialing)) {
            peer = from;
            dialing = "";
            groupName = p[1];
            password = p[2];
            creator = false;
            deadline = System.currentTimeMillis() + 10000;
        } else if (p[0].equals("end") && (from.equals(caller) || from.equals(dialing) || from.equals(peer))) {
            finish();
        }
    }

    static void tick() {
        if (!active()) return;
        boolean late = System.currentTimeMillis() > deadline;
        if (peer.isEmpty()) { if (late) hangUp(); return; }
        if (connected) {
            if (!group.equals(Voice.current())) hangUp(); // left the group by hand or voice chat dropped
            return;
        }
        UUID id = Voice.find(groupName);
        if (id != null && id.equals(Voice.current())) {
            group = id;
            connected = true;
            since = System.currentTimeMillis();
            if (creator) signal(peer, "ok:" + groupName + ":" + password);
        } else if (id != null && !creator && !joinSent) {
            joinSent = true;
            Voice.join(id, password);
        } else if (late) {
            Phone.notice("Не вдалося зайти в групу");
            hangUp();
        }
    }

    static void hangUp() {
        String other = caller + dialing + peer; // only one of them is ever set
        if (!other.isEmpty()) signal(other, "end");
        finish();
    }

    private static void finish() {
        if (groupName != null && Voice.current() != null && Voice.current().equals(Voice.find(groupName))) Voice.leave();
        reset();
        if (Phone.app == Phone.App.CALL) Phone.go(Phone.App.HOME);
        Phone.notice("Дзвінок завершено");
    }

    static void reset() {
        caller = dialing = peer = "";
        groupName = password = null;
        group = null;
        connected = joinSent = false;
    }

    private static String random(int length) {
        var r = new java.security.SecureRandom();
        var s = new StringBuilder();
        for (int i = 0; i < length; i++) s.append("abcdefghijkmnpqrstuvwxyz23456789".charAt(r.nextInt(32)));
        return s.toString();
    }
}
