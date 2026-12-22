package top.qwind.mykei.tool.game;

public final class CommandText {
    public static final int MAX_LENGTH = 4096;

    private CommandText() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Command must not be empty");
        }
        String command = raw.trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        command = command.trim();
        if (command.isEmpty()) {
            throw new IllegalArgumentException("Command must not be empty");
        }
        if (command.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Command is too long (max " + MAX_LENGTH + " chars)");
        }
        return command;
    }
}
