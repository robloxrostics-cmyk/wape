package ru.alphagrief.alphawipe;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;

public final class WipeJoinListener implements Listener {
    private final AlphaWipe plugin;
    public WipeJoinListener(AlphaWipe plugin) { this.plugin = plugin; }

    @EventHandler
    public void onLogin(PlayerLoginEvent event) {
        if (!plugin.isCountdownActive() || !plugin.getServer().hasWhitelist() || event.getPlayer().isOp()) return;
        event.disallow(PlayerLoginEvent.Result.KICK_WHITELIST, plugin.getKickMessage());
    }
}
