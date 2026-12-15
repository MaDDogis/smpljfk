package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalTime;

/** Zapis zdarzeń do pliku (logs/RRRR-MM-DD.log) i wysyłka na webhook Discorda. */
public class LogService {

    private final EventSmpPlugin plugin;
    private final HttpClient http = HttpClient.newHttpClient();

    public LogService(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    public void log(String cat, String text) {
        FileConfiguration c = plugin.getConfig();
        String plain = Util.stripTags(text);
        String line = "[" + LocalTime.now().withNano(0) + "] [" + cat + "] " + plain;

        if (c.getBoolean("log.file-enabled", true)) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(line));
        }
        if (c.getBoolean("log.discord-enabled", false) && c.getBoolean("log.cat." + cat, true)) {
            String url = c.getString("log.webhook", "");
            if (url != null && !url.isBlank()) webhook(url, "**[" + cat + "]** " + plain);
        }
    }

    private synchronized void write(String line) {
        File dir = new File(plugin.getDataFolder(), "logs");
        dir.mkdirs();
        try (FileWriter fw = new FileWriter(new File(dir, LocalDate.now() + ".log"), true)) {
            fw.write(line + System.lineSeparator());
        } catch (IOException ignored) {
        }
    }

    public void webhook(String url, String content) {
        try {
            String json = "{\"username\":\"EventSMP\",\"allowed_mentions\":{\"parse\":[]},\"content\":\"" + esc(content) + "\"}";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, java.nio.charset.StandardCharsets.UTF_8))
                    .build();
            http.sendAsync(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ex) {
            plugin.getLogger().warning("Błąd webhooka: " + ex.getMessage());
        }
    }

    private static String esc(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> {}
                default -> sb.append(ch);
            }
        }
        return sb.toString();
    }
}
