package me.rexsystems.rexJobs.menu;

import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.util.TextParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds menu items from config text. A lore line that is only a {token} whose value holds several lines
 * (separated by \n) expands into those lines; a token with an empty value removes its line.
 */
public final class MenuItems {

    private MenuItems() {
    }

    public static Material material(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(name.trim());
        return material == null || material.isAir() && fallback != null ? fallback : material;
    }

    public static ItemStack item(Material material, String name, List<String> lore, Map<String, String> tokens) {
        if (material == null || material.isAir()) {
            return null;
        }
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        meta.displayName(line(name, tokens));
        List<Component> lines = new ArrayList<>();
        for (String raw : lore) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.indexOf('}') == trimmed.length() - 1) {
                String key = trimmed.substring(1, trimmed.length() - 1);
                if (tokens.containsKey(key)) {
                    String value = tokens.get(key);
                    if (value == null || value.isEmpty()) {
                        continue;
                    }
                    for (String part : value.split("\n", -1)) {
                        lines.add(line(part, Map.of()));
                    }
                    continue;
                }
            }
            lines.add(line(raw, tokens));
        }
        meta.lore(lines);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack item(ConfigurationSection section, Material fallback, Map<String, String> tokens) {
        if (section == null) {
            return null;
        }
        return item(material(section.getString("material"), fallback), section.getString("name", " "),
                section.getStringList("lore"), tokens);
    }

    public static ItemStack filler(String material) {
        Material type = material(material, null);
        return type == null ? null : item(type, " ", List.of(), Map.of());
    }

    public static ItemStack glow(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static Component line(String raw, Map<String, String> tokens) {
        String text = tokens.isEmpty() ? raw : TextParser.applyRaw(raw, tokens);
        return TextParser.parse(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Joins lines for a multi-line token.
     */
    public static String lines(List<String> lines) {
        return String.join("\n", lines);
    }

    public static String pretty(String key) {
        String words = key.toLowerCase(Locale.ROOT).replace('_', ' ');
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static Map<String, String> tokens(String... pairs) {
        java.util.HashMap<String, String> map = new java.util.HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1] == null ? "" : pairs[i + 1]);
        }
        return map;
    }

    static String fill(String template, String... pairs) {
        return Messages.fill(template, pairs);
    }
}
