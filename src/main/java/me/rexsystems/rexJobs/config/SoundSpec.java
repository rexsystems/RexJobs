package me.rexsystems.rexJobs.config;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.entity.Player;

public record SoundSpec(boolean enabled, String sound, float volume, float pitch) {

    public void play(Player player) {
        if (!enabled || player == null || sound == null || sound.isBlank()) {
            return;
        }
        Key key;
        try {
            key = Key.key(sound.trim().toLowerCase(java.util.Locale.ROOT));
        } catch (Exception ex) {
            return;
        }
        player.playSound(Sound.sound(key, Sound.Source.MASTER, volume, pitch));
    }
}
