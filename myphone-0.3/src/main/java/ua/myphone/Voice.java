package ua.myphone;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.net.ClientServerNetManager;
import de.maxhenkel.voicechat.net.CreateGroupPacket;
import de.maxhenkel.voicechat.net.JoinGroupPacket;
import de.maxhenkel.voicechat.net.LeaveGroupPacket;
import de.maxhenkel.voicechat.voice.client.ClientManager;

import java.util.UUID;

/** Everything that touches Simple Voice Chat internals is here. */
final class Voice {
    static boolean ready() {
        // The client exists only after the server's voice chat has accepted us.
        var client = ClientManager.getClient();
        return client != null && client.getConnection() != null && client.getConnection().isInitialized();
    }

    static void create(String name, String password) {
        ClientServerNetManager.sendToServer(new CreateGroupPacket(name, password, Group.Type.OPEN));
    }

    static void join(UUID id, String password) {
        ClientServerNetManager.sendToServer(new JoinGroupPacket(id, password));
    }

    static void leave() { ClientServerNetManager.sendToServer(new LeaveGroupPacket()); }

    static UUID find(String name) {
        for (var g : ClientManager.getGroupManager().getGroups())
            if (g.getName().equals(name)) return g.getId();
        return null;
    }

    static UUID current() { return ClientManager.getPlayerStateManager().getGroupID(); }
    static boolean muted() { return ClientManager.getPlayerStateManager().isMuted(); }
    static void toggleMute() { ClientManager.getPlayerStateManager().setMuted(!muted()); }
}
