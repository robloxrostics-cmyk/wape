package ru.alphagrief.alphawipe;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class AlphaWipe extends JavaPlugin {
    private final List<EconomyProvider> economyProviders = new ArrayList<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLogger().info("AlphaWipe enabled. Economy integrations are API-only and safe by default.");
        getServer().getPluginManager().registerEvents(new WipeJoinListener(this), this);
        getServer().getScheduler().runTask(this, this::detectEconomies);
    }

    public void detectEconomies() {
        economyProviders.clear();
        // A provider is registered only when a compatible, explicit integration exists.
        // We deliberately do not edit unknown plugin data files or databases.
        getLogger().info("Economy detection: scanning installed plugins for supported integrations...");
        getLogger().info("No economy provider is bundled yet. Configure a provider after identifying the economy plugin.");
    }

    public List<EconomyProvider> getEconomyProviders() {
        return List.copyOf(economyProviders);
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private void msg(CommandSender sender, String text) {
        sender.sendMessage(color(getConfig().getString("settings.prefix", "&6AlphaWipe &8» &7") + text));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("cleareco") || name.equals("clearrubles")) {
            if (!sender.hasPermission("alphawipe.economy.reset")) {
                msg(sender, "&cНедостаточно прав.");
                return true;
            }
            String kind = name.equals("cleareco") ? "монет" : "рилликов";
            msg(sender, "&eСброс " + kind + " не выполнен: подходящая интеграция экономики не настроена.");
            msg(sender, "&7Используй &e/wipe detect &7и посмотри &e/wipe integrations&7.");
            msg(sender, "&cДанные не изменялись.");
            return true;
        }

        if (name.equals("wipe")) {
            if (!sender.hasPermission("alphawipe.admin")) {
                msg(sender, "&cНедостаточно прав.");
                return true;
            }
            if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
                msg(sender, "&aAlphaWipe работает. Интервал: &e" +
                        getConfig().getInt("wipe.interval-days", 30) + " дней&a.");
                return true;
            }
            switch (args[0].toLowerCase()) {
                case "detect" -> {
                    detectEconomies();
                    msg(sender, "&aПроверка плагинов запущена. Подробности смотри в консоли.");
                }
                case "integrations" -> {
                    if (economyProviders.isEmpty()) {
                        msg(sender, "&eПоддерживаемые интеграции экономики не обнаружены.");
                        msg(sender, "&7Никакие данные не изменялись.");
                    } else {
                        for (EconomyProvider provider : economyProviders) msg(sender, "&aНайдено: &f" + provider.getName());
                    }
                }
                case "start" -> msg(sender, "&cПолный вайп пока не активирован: сначала настрой интеграции и резервное копирование.");
                case "cancel" -> msg(sender, "&eАктивного отсчёта нет.");
                default -> msg(sender, "&7Команды: /wipe status, detect, integrations, start, cancel");
            }
            return true;
        }
        return false;
    }
}
