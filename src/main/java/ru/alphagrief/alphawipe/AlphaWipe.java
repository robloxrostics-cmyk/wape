package ru.alphagrief.alphawipe;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class AlphaWipe extends JavaPlugin {
    private long wipeEndAt;
    private long lastAnnouncementMinute = Long.MIN_VALUE;
    private boolean whitelistWasEnabled;

    @Override public void onEnable() {
        saveDefaultConfig();
        wipeEndAt = getConfig().getLong("wipe.end-at", 0L);
        whitelistWasEnabled = getConfig().getBoolean("wipe.whitelist-was-enabled", false);
        Bukkit.getPluginManager().registerEvents(new WipeJoinListener(this), this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
        getLogger().info("AlphaWipe enabled.");
    }

    private String c(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    public void msg(CommandSender sender, String s) {
        sender.sendMessage(c(getConfig().getString("settings.prefix", "&6AlphaWipe &8» &7") + s));
    }
    public boolean isCountdownActive() { return wipeEndAt > 0L; }
    public String getRemainingText() {
        long seconds = Math.max(0, (wipeEndAt - System.currentTimeMillis()) / 1000L);
        long d = seconds / 86400; seconds %= 86400;
        long h = seconds / 3600; seconds %= 3600;
        long m = seconds / 60; seconds %= 60;
        return (d > 0 ? d + "д " : "") + String.format("%02d:%02d:%02d", h, m, seconds);
    }
    public String getKickMessage() {
        List<String> lines = getConfig().getStringList("wipe.kick-message");
        if (lines.isEmpty()) lines = List.of("&6AlphaGrief", "&cСЕРВЕР НА ВАЙПЕ!", "&7Осталось: &e%time%", "&aПосле вайпа можно будет зайти!");
        return c(String.join("\n", lines).replace("%time%", getRemainingText()));
    }

    private void tick() {
        if (!isCountdownActive()) return;
        long remaining = wipeEndAt - System.currentTimeMillis();
        if (remaining <= 0) { finishWipe(); return; }
        long minutes = TimeUnit.MILLISECONDS.toMinutes(remaining);
        int whitelistAt = getConfig().getInt("wipe.whitelist-before-minutes", 60);
        if (minutes <= whitelistAt && !Bukkit.hasWhitelist()) {
            Bukkit.setWhitelist(true);
            for (var player : Bukkit.getOnlinePlayers()) {
                if (!player.isOp()) player.kickPlayer(getKickMessage());
            }
        }
        for (int mark : getConfig().getIntegerList("wipe.announcement-minutes")) {
            if (minutes == mark && lastAnnouncementMinute != mark) {
                lastAnnouncementMinute = mark;
                Bukkit.broadcastMessage(c("&6AlphaWipe &8» &7Вайп через &e" + mark + " мин."));
            }
        }
    }

    private void finishWipe() {
        Bukkit.getScheduler().runTask(this, () -> {
            Bukkit.broadcastMessage(c("&6AlphaWipe &8» &cНачинается техническая очистка. Сервер закрыт."));
            if (!Bukkit.hasWhitelist()) { whitelistWasEnabled = false; Bukkit.setWhitelist(true); }
            for (var p : new ArrayList<>(Bukkit.getOnlinePlayers())) if (!p.isOp()) p.kickPlayer(c("&cВыполняется вайп. Зайдите после открытия."));
            int coins = runPerPlayer("economy.per-player.coins");
            int rubles = runPerPlayer("economy.per-player.rubles");
            int clan = runGlobal("clans.commands");
            int regions = runGlobal("worldguard.commands");
            int after = runGlobal("after-wipe.commands");
            getLogger().info("Wipe commands dispatched. accounts=" + Bukkit.getOfflinePlayers().length + ", coins=" + coins + ", rubles=" + rubles + ", clanCommands=" + clan + ", regionCommands=" + regions + ", afterCommands=" + after);
            wipeEndAt = 0L;
            getConfig().set("wipe.end-at", 0L);
            saveConfig();
            if (!whitelistWasEnabled) Bukkit.setWhitelist(false);
            Bukkit.broadcastMessage(c("&6AlphaWipe &8» &aКоманды вайпа выполнены. Проверьте мир и откройте сервер."));
        });
    }

    private int runPerPlayer(String path) {
        List<String> templates = getConfig().getStringList(path);
        if (templates.isEmpty()) return 0;
        int count = 0;
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            for (String template : templates) {
                String command = template.replace("%player%", player.getName() == null ? player.getUniqueId().toString() : player.getName())
                        .replace("%uuid%", player.getUniqueId().toString());
                if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) count++;
            }
        }
        return count;
    }

    private int runGlobal(String path) {
        int count = 0;
        for (String command : getConfig().getStringList(path)) {
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) count++;
        }
        return count;
    }

    private void resetEconomy(CommandSender sender, String key) {
        if (!sender.hasPermission("alphawipe.economy.reset")) { msg(sender, "&cНедостаточно прав."); return; }
        String path = "economy.per-player." + key;
        List<String> commands = getConfig().getStringList(path);
        if (commands.isEmpty()) {
            msg(sender, "&cНе настроены команды сброса: &e" + path);
            msg(sender, "&7Добавь команды с %player% и при необходимости %uuid% в config.yml.");
            return;
        }
        int count = runPerPlayer(path);
        msg(sender, "&aКоманды сброса отправлены для &e" + Bukkit.getOfflinePlayers().length + " &aаккаунтов. Вызовов: &e" + count);
        msg(sender, "&7Проверь синтаксис команд и консоль своего экономического плагина.");
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("cleareco")) { resetEconomy(sender, "coins"); return true; }
        if (name.equals("clearrubles")) { resetEconomy(sender, "rubles"); return true; }
        if (!sender.hasPermission("alphawipe.admin")) { msg(sender, "&cНедостаточно прав."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            msg(sender, isCountdownActive() ? "&eДо вайпа: &f" + getRemainingText() : "&aОтсчёт не запущен.");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "start" -> {
                if (args.length < 2) { msg(sender, "&cИспользование: /wipe start <минуты>"); return true; }
                try {
                    long minutes = Long.parseLong(args[1]);
                    if (minutes < 1) throw new NumberFormatException();
                    wipeEndAt = System.currentTimeMillis() + minutes * 60_000L;
                    whitelistWasEnabled = Bukkit.hasWhitelist();
                    getConfig().set("wipe.whitelist-was-enabled", whitelistWasEnabled);
                    lastAnnouncementMinute = Long.MIN_VALUE;
                    getConfig().set("wipe.end-at", wipeEndAt);
                    saveConfig();
                    msg(sender, "&aОтсчёт запущен на &e" + minutes + " &aмин.");
                } catch (NumberFormatException ex) { msg(sender, "&cУкажи число минут больше нуля."); }
            }
            case "cancel" -> {
                wipeEndAt = 0L; getConfig().set("wipe.end-at", 0L); saveConfig();
                if (!whitelistWasEnabled) Bukkit.setWhitelist(false);
                msg(sender, "&eОтсчёт отменён.");
            }
            case "detect", "integrations" -> {
                msg(sender, "&eЭкономика сбрасывается командами из config.yml.");
                msg(sender, "&7Онлайн и офлайн аккаунты: Bukkit OfflinePlayer list.");
            }
            case "reload" -> { reloadConfig(); msg(sender, "&aКонфигурация перезагружена."); }
            default -> msg(sender, "&7/wipe status, start <минуты>, cancel, detect, reload");
        }
        return true;
    }
}
