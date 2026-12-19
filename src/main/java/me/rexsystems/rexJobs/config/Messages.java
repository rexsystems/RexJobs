package me.rexsystems.rexJobs.config;

import me.rexsystems.rexJobs.util.TextParser;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The {@code messages:} section. Tokens are passed as key/value pairs: {@code send(player, "joined", "job", name)}.
 * Values are inserted as written, so job names keep their colours; anything a player typed must go through
 * {@link #esc(String)} first.
 */
public final class Messages {

    private final ConfigurationSection section;
    private final String prefix;

    public Messages(ConfigurationSection section) {
        this.section = section == null ? new YamlConfiguration() : section;
        this.prefix = this.section.getString("prefix", "");
    }

    public String raw(String key) {
        return section.getString(key, "").replace("<prefix>", prefix);
    }

    public List<String> list(String key) {
        List<String> out = new ArrayList<>();
        if (section.isList(key)) {
            for (String line : section.getStringList(key)) {
                out.add(line.replace("<prefix>", prefix));
            }
        } else {
            String single = section.getString(key);
            if (single != null && !single.isEmpty()) {
                out.add(single.replace("<prefix>", prefix));
            }
        }
        return out;
    }

    public String format(String key, String... tokens) {
        return fill(raw(key), tokens);
    }

    public Component component(String key, String... tokens) {
        return TextParser.parse(format(key, tokens));
    }

    public void send(CommandSender sender, String key, String... tokens) {
        String text = format(key, tokens);
        if (sender != null && !text.isBlank()) {
            sender.sendMessage(TextParser.parse(text));
        }
    }

    public void sendList(CommandSender sender, String key, String... tokens) {
        for (String line : list(key)) {
            sender.sendMessage(TextParser.parse(fill(line, tokens)));
        }
    }

    public void broadcast(String key, String... tokens) {
        String text = format(key, tokens);
        if (!text.isBlank()) {
            Bukkit.getServer().broadcast(TextParser.parse(text));
        }
    }

    /**
     * Action name for menus and chat, falling back to the raw name for custom actions.
     */
    public String action(String type) {
        String value = section.getString("actions." + type.toLowerCase(java.util.Locale.ROOT));
        if (value != null) {
            return value;
        }
        String words = type.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    public static String fill(String template, String... tokens) {
        if (template == null || template.isEmpty() || tokens.length == 0) {
            return template == null ? "" : template;
        }
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i + 1 < tokens.length; i += 2) {
            map.put(tokens[i], tokens[i + 1] == null ? "" : tokens[i + 1]);
        }
        return TextParser.applyRaw(template, map);
    }

    public static String esc(String value) {
        return TextParser.escapeValue(value);
    }
}
