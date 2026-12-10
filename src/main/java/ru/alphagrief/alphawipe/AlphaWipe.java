package ru.alphagrief.alphawipe;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class AlphaWipe extends JavaPlugin {
    private long wipeEndAt;
    private long lastAnnouncementMinute = Long.MIN_VALUE;
    private boolean whitelistWasEnabled;
    private Economy vaultEconomy;
    private boolean wipeRunning;

    @Override public void onEnable() {
        saveDefaultConfig();
        wipeEndAt = getConfig().getLong("wipe.end-at", 0L);
        whitelistWasEnabled = getConfig().getBoolean("wipe.whitelist-was-enabled", false);
        Bukkit.getPluginManager().registerEvents(new WipeJoinListener(this), this);
        setupVault();
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
        getLogger().info("AlphaWipe enabled. Vault: " + (vaultEconomy != null) + ", WorldGuard: " + Bukkit.getPluginManager().isPluginEnabled("WorldGuard"));
    }

    private void setupVault() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) return;
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp != null) vaultEconomy = rsp.getProvider();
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
        if (!isCountdownActive() || wipeRunning) return;
        long remaining = wipeEndAt - System.currentTimeMillis();
        if (remaining <= 0) { executeWipe(); return; }
        long minutes = (remaining + 59_999L) / 60_000L;
        int whitelistAt = getConfig().getInt("wipe.whitelist-before-minutes", 60);
        if (minutes <= whitelistAt && !Bukkit.hasWhitelist()) {
            whitelistWasEnabled = false;
            Bukkit.setWhitelist(true);
            getConfig().set("wipe.whitelist-was-enabled", false);
            saveConfig();
            for (Player player : Bukkit.getOnlinePlayers()) if (!player.isOp()) player.kickPlayer(getKickMessage());
        }
        for (int mark : getConfig().getIntegerList("wipe.announcement-minutes")) {
            if (minutes == mark && lastAnnouncementMinute != mark) {
                lastAnnouncementMinute = mark;
                Bukkit.broadcastMessage(c("&6AlphaWipe &8» &7Вайп через &e" + mark + " мин."));
            }
        }
    }

    private void executeWipe() {
        if (wipeRunning) return;
        wipeRunning = true;
        Bukkit.setWhitelist(true);
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) if (!p.isOp()) p.kickPlayer(c("&cВыполняется вайп. После открытия можно будет зайти."));
        Bukkit.broadcastMessage(c("&6AlphaWipe &8» &cНачинается вайп. Сервер закрыт для игроков."));
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                backupConfiguredWorlds();
                Bukkit.getScheduler().runTask(this, this::performWipeOnMainThread);
            } catch (Exception ex) {
                getLogger().severe("Backup failed; wipe aborted to protect data: " + ex.getMessage());
                Bukkit.getScheduler().runTask(this, () -> {
                    Bukkit.broadcastMessage(c("&6AlphaWipe &8» &cРезервная копия не создана. Вайп отменён, whitelist оставлен включённым."));
                    wipeRunning = false;
                    wipeEndAt = 0L; getConfig().set("wipe.end-at", 0L); saveConfig();
                });
            }
        });
    }

    private void backupConfiguredWorlds() throws IOException {
        if (!getConfig().getBoolean("backup.enabled", true)) return;
        Path root = getServer().getWorldContainer().toPath();
        Path backupDir = getDataFolder().toPath().resolve(getConfig().getString("backup.directory", "backups"));
        Files.createDirectories(backupDir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path zip = backupDir.resolve("wipe-" + stamp + ".zip");
        List<String> names = getConfig().getStringList("wipe.worlds");
        try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zip)))) {
            for (String name : names) {
                Path folder = root.resolve(name).normalize();
                if (!folder.startsWith(root) || !Files.isDirectory(folder)) continue;
                try (var stream = Files.walk(folder)) {
                    for (Path file : stream.filter(Files::isRegularFile).toList()) {
                        String entry = root.relativize(file).toString().replace('\\', '/');
                        out.putNextEntry(new ZipEntry(entry));
                        Files.copy(file, out);
                        out.closeEntry();
                    }
                }
            }
        }
        getLogger().info("Backup created: " + zip);
    }

    private void performWipeOnMainThread() {
        try {
            int coins = resetVaultEconomy();
            int rubles = resetRublesBalances();
            int clanCommands = runCommands("clans.commands");
            int regionCount = clearWorldGuardRegions();
            int regionCommands = runCommands("worldguard.commands");
            resetConfiguredWorlds();
            int after = runCommands("after-wipe.commands");
            getLogger().info("Wipe complete. Vault accounts reset=" + coins + ", ruble command calls=" + rubles + ", clan commands=" + clanCommands + ", WorldGuard regions removed=" + regionCount + ", WG commands=" + regionCommands + ", after commands=" + after);
            wipeEndAt = 0L; getConfig().set("wipe.end-at", 0L); saveConfig();
            if (!whitelistWasEnabled) Bukkit.setWhitelist(false);
            Bukkit.broadcastMessage(c("&6AlphaWipe &8» &aНовый сезон подготовлен! Сервер открыт."));
            wipeRunning = false;
        } catch (Exception ex) {
            getLogger().severe("Wipe failed; whitelist remains enabled: " + ex.getMessage());
            Bukkit.broadcastMessage(c("&6AlphaWipe &8» &cВайп завершился с ошибкой. Сервер остаётся закрытым; смотри консоль."));
            wipeRunning = false;
            wipeEndAt = 0L; getConfig().set("wipe.end-at", 0L); saveConfig();
        }
    }

    private int resetVaultEconomy() {
        if (vaultEconomy == null) return 0;
        int changed = 0;
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            try {
                if (!vaultEconomy.hasAccount(player)) continue;
                double balance = vaultEconomy.getBalance(player);
                if (balance > 0) {
                    var response = vaultEconomy.withdrawPlayer(player, balance);
                    if (response.transactionSuccess()) changed++;
                } else if (balance < 0) {
                    var response = vaultEconomy.depositPlayer(player, -balance);
                    if (response.transactionSuccess()) changed++;
                }
            } catch (Exception ex) { getLogger().warning("Vault reset failed for " + player.getUniqueId() + ": " + ex.getMessage()); }
        }
        return changed;
    }

    private int resetRublesBalances() {
        Pattern pattern = Pattern.compile("(?iu)Баланс\\s+[^:]+:\\s*([0-9][0-9\\s.,]*)\\s*риллик(?:ов|а)?");
        int changed = 0;
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            String playerName = player.getName();
            if (playerName == null || playerName.isBlank()) continue;
            List<String> output = new ArrayList<>();
            ConsoleCommandSender capture = (ConsoleCommandSender) Proxy.newProxyInstance(ConsoleCommandSender.class.getClassLoader(), new Class<?>[]{ConsoleCommandSender.class}, (proxy, method, args) -> {
                if (method.getName().equals("sendMessage") && args != null) {
                    Object value = args[args.length - 1];
                    if (value instanceof String message) output.add(ChatColor.stripColor(message));
                    if (value instanceof String[] messages) for (String message : messages) output.add(ChatColor.stripColor(message));
                    return null;
                }
                if (method.getName().equals("hasPermission") || method.getName().equals("isOp")) return true;
                if (method.getName().equals("getName")) return "AlphaWipe";
                if (method.getName().equals("toString")) return "AlphaWipeBalanceCapture";
                if (method.getReturnType() == boolean.class) return false;
                if (method.getReturnType() == int.class) return 0;
                if (method.getReturnType() == long.class) return 0L;
                return null;
            });
            try {
                Bukkit.dispatchCommand(capture, "rubles balance " + playerName);
                Matcher matcher = pattern.matcher(String.join(" ", output));
                if (!matcher.find()) { getLogger().warning("Could not parse rubles balance for " + playerName + ": " + output); continue; }
                BigDecimal balance = new BigDecimal(matcher.group(1).replaceAll("[\\s,]", ""));
                if (balance.signum() <= 0) continue;
                String amount = balance.stripTrailingZeros().toPlainString();
                if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "rubles remove " + playerName + " " + amount)) {
                    changed++;
                    getLogger().info("Removed " + amount + " rubles from " + playerName);
                }
            } catch (Exception ex) { getLogger().warning("Rubles reset failed for " + playerName + ": " + ex.getMessage()); }
        }
        return changed;
    }

    private int runPerPlayer(String path) {
        List<String> templates = getConfig().getStringList(path);
        if (templates.isEmpty()) return 0;
        int calls = 0;
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            String playerName = player.getName() == null ? player.getUniqueId().toString() : player.getName();
            for (String template : templates) {
                String command = template.replace("%player%", playerName).replace("%uuid%", player.getUniqueId().toString());
                if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) calls++;
            }
        }
        return calls;
    }

    private int runCommands(String path) {
        int calls = 0;
        for (String command : getConfig().getStringList(path)) if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) calls++;
        return calls;
    }

    private int clearWorldGuardRegions() {
        if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) return 0;
        int removed = 0;
        for (String worldName : getConfig().getStringList("wipe.worlds")) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) continue;
            try {
                RegionManager manager = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
                if (manager == null) continue;
                List<String> ids = new ArrayList<>(manager.getRegions().keySet());
                for (String id : ids) manager.removeRegion(id);
                manager.save();
                removed += ids.size();
            } catch (Exception ex) { getLogger().warning("WorldGuard region reset failed in " + worldName + ": " + ex.getMessage()); }
        }
        return removed;
    }

    private void resetConfiguredWorlds() throws IOException {
        if (!getConfig().getBoolean("wipe.regenerate-worlds", true)) return;
        Path container = getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
        for (String name : getConfig().getStringList("wipe.worlds")) {
            World world = Bukkit.getWorld(name);
            if (world != null) {
                if (world.getPlayers().size() > 0) throw new IllegalStateException("World still has players: " + name);
                if (!Bukkit.unloadWorld(world, false)) throw new IllegalStateException("Could not unload world: " + name);
            }
            Path folder = container.resolve(name).normalize();
            if (!folder.startsWith(container) || folder.equals(container)) throw new IllegalArgumentException("Unsafe world path: " + name);
            if (Files.exists(folder)) {
                try (var walk = Files.walk(folder)) {
                    for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                }
            }
            long seed = getConfig().getBoolean("wipe.random-seed", true) ? new SecureRandom().nextLong() : 0L;
            WorldCreator creator = new WorldCreator(name).seed(seed);
            if (Bukkit.createWorld(creator) == null) throw new IllegalStateException("Could not create world: " + name);
            getLogger().info("World regenerated: " + name + " seed=" + seed);
        }
    }

    private void resetEconomy(CommandSender sender, String key) {
        if (!sender.hasPermission("alphawipe.economy.reset")) { msg(sender, "&cНедостаточно прав."); return; }
        if (key.equals("coins") && vaultEconomy != null) {
            int count = resetVaultEconomy();
            msg(sender, "&aБаланс Vault обнулён. Аккаунтов изменено: &e" + count);
            return;
        }
        String path = "economy.per-player." + key;
        List<String> commands = getConfig().getStringList(path);
        if (commands.isEmpty()) {
            msg(sender, "&cДля этой валюты нет настроенных команд в config.yml.");
            msg(sender, "&7Добавь команду с %player% или %uuid%. Никакие данные не изменены.");
            return;
        }
        if (key.equals("rubles")) {
            int count = resetRublesBalances();
            msg(sender, "&aРиллики обнулены. Игроков с изменённым балансом: &e" + count);
            return;
        }
        int count = runPerPlayer(path);
        msg(sender, "&aКоманды отправлены для &e" + Bukkit.getOfflinePlayers().length + " &aаккаунтов. Вызовов: &e" + count);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("cleareco")) { resetEconomy(sender, "coins"); return true; }
        if (name.equals("clearrubles")) { resetEconomy(sender, "rubles"); return true; }
        if (!sender.hasPermission("alphawipe.admin")) { msg(sender, "&cНедостаточно прав."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            msg(sender, isCountdownActive() ? "&eДо вайпа: &f" + getRemainingText() : "&aОтсчёт не запущен.");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                if (args.length < 2) { msg(sender, "&cИспользование: /wipe start <минуты>"); return true; }
                try {
                    long minutes = Long.parseLong(args[1]);
                    if (minutes < 1 || minutes > 525600) throw new NumberFormatException();
                    if (wipeRunning) { msg(sender, "&cВайп уже выполняется."); return true; }
                    whitelistWasEnabled = Bukkit.hasWhitelist();
                    wipeEndAt = System.currentTimeMillis() + minutes * 60_000L;
                    lastAnnouncementMinute = Long.MIN_VALUE;
                    getConfig().set("wipe.whitelist-was-enabled", whitelistWasEnabled);
                    getConfig().set("wipe.end-at", wipeEndAt); saveConfig();
                    msg(sender, "&aОтсчёт запущен на &e" + minutes + " &aмин.");
                } catch (NumberFormatException ex) { msg(sender, "&cУкажи минуты от 1 до 525600."); }
            }
            case "cancel" -> {
                if (wipeRunning) { msg(sender, "&cВайп уже выполняется, отмена невозможна."); return true; }
                wipeEndAt = 0L; getConfig().set("wipe.end-at", 0L); saveConfig();
                if (!whitelistWasEnabled) Bukkit.setWhitelist(false);
                msg(sender, "&eОтсчёт отменён.");
            }
            case "detect", "integrations" -> {
                setupVault();
                msg(sender, "&7Vault: " + (vaultEconomy == null ? "&cне найден" : "&aподключён"));
                msg(sender, "&7WorldGuard: " + (Bukkit.getPluginManager().isPluginEnabled("WorldGuard") ? "&aподключён" : "&cне найден"));
                msg(sender, "&7Риллики: &eнастраиваются командами economy.per-player.rubles.");
            }
            case "reload" -> { reloadConfig(); setupVault(); msg(sender, "&aКонфигурация перезагружена."); }
            default -> msg(sender, "&7/wipe status, start <минуты>, cancel, detect, reload");
        }
        return true;
    }
}
