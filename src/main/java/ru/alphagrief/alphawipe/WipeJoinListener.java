package ru.alphagrief.alphawipe;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;

import java.util.List;

public final class WipeJoinListener implements Listener {
    private final AlphaWipe plugin;

    public WipeJoinListener(AlphaWipe plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onLogin(PlayerLoginEvent event) {
        if (!plugin.getConfig().getBoolean("pre-wipe.enabled", true)) return;
        // The listener displays maintenance text only while the host has enabled whitelist.
        if (!plugin.getServer().hasWhitelist() || event.getPlayer().isOp()) return;

        List<String> lines = plugin.getConfig().getStringList("pre-wipe.kick-message");
        String message = String.join("\n", lines).replace("%time%", "идёт подготовка вайпа");
        event.disallow(PlayerLoginEvent.Result.KICK_WHITELIST,
                ChatColor.translateAlternateColorCodes('&', message));
    }
}
