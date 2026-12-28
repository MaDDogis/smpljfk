package pl.eventsmp;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

public class YamlFile {

    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration y;

    public YamlFile(JavaPlugin plugin, String name) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), name);
        load();
    }

    public void load() {
        file.getParentFile().mkdirs();
        y = YamlConfiguration.loadConfiguration(file);
    }

    public boolean exists() { return file.exists(); }

    public YamlConfiguration get() { return y; }

    public File file() { return file; }

    public void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie udało się zapisać " + file.getName() + ": " + e.getMessage());
        }
    }
}
