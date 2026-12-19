package me.rexsystems.rexJobs.job;

import java.util.List;

/**
 * What a player gets on reaching a level: money, console commands and a message. Commands and the message may use
 * {player}, {job} and {level}.
 */
public record LevelReward(double money, List<String> commands, String message) {

    public LevelReward {
        commands = commands == null ? List.of() : List.copyOf(commands);
        message = message == null ? "" : message;
    }

    public boolean isEmpty() {
        return money <= 0 && commands.isEmpty() && message.isBlank();
    }
}
