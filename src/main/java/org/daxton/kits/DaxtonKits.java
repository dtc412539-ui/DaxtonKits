package org.daxton.kits;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class DaxtonKits extends JavaPlugin implements Listener, CommandExecutor {

    private File kitsFile;
    private File cooldownFile;
    private YamlConfiguration kits;
    private YamlConfiguration cooldowns;

    private final Map<UUID, String> previewing = new HashMap<>();
    private final Map<UUID, Map<Integer, String>> menuSlots = new HashMap<>();

    private static final String MENU = "Kits";
    private static final String PREVIEW = "Kit Preview: ";

    @Override
    public void onEnable() {
        kitsFile = new File(getDataFolder(), "kits.yml");
        cooldownFile = new File(getDataFolder(), "cooldowns.yml");

        getDataFolder().mkdirs();

        if (!kitsFile.exists()) {
            try { kitsFile.createNewFile(); }
            catch (IOException e) { e.printStackTrace(); }
        }

        if (!cooldownFile.exists()) {
            try { cooldownFile.createNewFile(); }
            catch (IOException e) { e.printStackTrace(); }
        }

        kits = YamlConfiguration.loadConfiguration(kitsFile);
        cooldowns = YamlConfiguration.loadConfiguration(cooldownFile);

        getCommand("kit").setExecutor(this);
        getCommand("kits").setExecutor(this);

        Bukkit.getPluginManager().registerEvents(this, this);

        getLogger().info("DaxtonKits enabled!");
    }

    @Override
    public void onDisable() {
        saveFiles();
    }

    private void saveFiles() {
        try {
            kits.save(kitsFile);
            cooldowns.save(cooldownFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private boolean isAdmin(CommandSender sender) {
        return sender.isOp() || sender.hasPermission("daxtonkits.admin");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {

        if (command.getName().equalsIgnoreCase("kits")) {
            if (sender instanceof Player player) openMenu(player);
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("/kit create <name>");
            sender.sendMessage("/kit delete <name>");
            sender.sendMessage("/kit price <name> <amount>");
            sender.sendMessage("/kit cooldown <name> <seconds>");
            sender.sendMessage("/kit claim <name>");
            return true;
        }

        String action = args[0].toLowerCase(Locale.ROOT);

        if (action.equals("claim")) {
            if (sender instanceof Player player && args.length >= 2) {
                claimKit(player, args[1]);
            }
            return true;
        }

        if (!isAdmin(sender)) {
            sender.sendMessage(ChatColor.RED + "No permission.");
            return true;
        }

        if (action.equals("create")) {
            if (!(sender instanceof Player player) || args.length < 2) return true;

            String name = key(args[1]);

            if (kits.contains("kits." + name)) {
                sender.sendMessage("That kit already exists.");
                return true;
            }

            ConfigurationSection section =
                    kits.createSection("kits." + name);

            section.set("name", args[1]);
            section.set("price", 0.0);
            section.set("cooldown", 0);
            section.set("icon", "CHEST");
            section.set("items",
                    Arrays.asList(player.getInventory().getStorageContents()));
            section.set("armor",
                    Arrays.asList(player.getInventory().getArmorContents()));
            section.set("offhand",
                    player.getInventory().getItemInOffHand());

            saveFiles();

            sender.sendMessage(ChatColor.GREEN +
                    "Created kit " + args[1] + "! It is FREE by default.");
            return true;
        }

        if (action.equals("delete") && args.length >= 2) {
            kits.set("kits." + key(args[1]), null);
            saveFiles();
            sender.sendMessage("Kit deleted.");
            return true;
        }

        if (action.equals("price") && args.length >= 3) {
            try {
                double price = Double.parseDouble(args[2]);

                if (price < 0 || !kits.contains("kits." + key(args[1]))) {
                    sender.sendMessage("Invalid price or kit.");
                    return true;
                }

                kits.set("kits." + key(args[1]) + ".price", price);
                saveFiles();

                sender.sendMessage("Kit price set to " + price);
            } catch (NumberFormatException e) {
                sender.sendMessage("Enter a valid number.");
            }
            return true;
        }

        if (action.equals("cooldown") && args.length >= 3) {
            try {
                int seconds = Integer.parseInt(args[2]);

                if (seconds < 0 || !kits.contains("kits." + key(args[1]))) {
                    sender.sendMessage("Invalid cooldown or kit.");
                    return true;
                }

                kits.set("kits." + key(args[1]) + ".cooldown", seconds);
                saveFiles();

                sender.sendMessage("Cooldown updated.");
            } catch (NumberFormatException e) {
                sender.sendMessage("Enter a valid number of seconds.");
            }
            return true;
        }

        sender.sendMessage("Unknown command.");
        return true;
    }

    private void openMenu(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 54, MENU);

        Map<Integer, String> slots = new HashMap<>();

        ConfigurationSection section =
                kits.getConfigurationSection("kits");

        if (section != null) {
            int slot = 0;

            for (String name : section.getKeys(false)) {
                if (slot >= 54) break;

                ConfigurationSection kit =
                        kits.getConfigurationSection("kits." + name);

                Material icon = Material.matchMaterial(
                        kit.getString("icon", "CHEST"));

                if (icon == null) icon = Material.CHEST;

                ItemStack item = new ItemStack(icon);
                ItemMeta meta = item.getItemMeta();

                meta.setDisplayName(ChatColor.GREEN +
                        kit.getString("name", name));

                double price = kit.getDouble("price", 0);

                meta.setLore(Arrays.asList(
                        ChatColor.GRAY + "Price: " + price,
                        ChatColor.YELLOW + "Click to preview"
                ));

                item.setItemMeta(meta);
                inventory.setItem(slot, item);

                slots.put(slot, name);
                slot++;
            }
        }

        menuSlots.put(player.getUniqueId(), slots);
        player.openInventory(inventory);
    }

    private void openPreview(Player player, String name) {
        ConfigurationSection kit =
                kits.getConfigurationSection("kits." + name);

        if (kit == null) return;

        Inventory inventory = Bukkit.createInventory(
                null, 54, PREVIEW + name);

        List<?> items = kit.getList("items", Collections.emptyList());

        int slot = 0;

        for (Object object : items) {
            if (slot >= 45) break;

            if (object instanceof ItemStack item &&
                    item.getType() != Material.AIR) {
                inventory.setItem(slot++, item.clone());
            }
        }

        ItemStack claim = new ItemStack(Material.LIME_CONCRETE);
        ItemMeta meta = claim.getItemMeta();

        meta.setDisplayName(ChatColor.GREEN + "CLAIM KIT");
        claim.setItemMeta(meta);

        inventory.setItem(49, claim);

        previewing.put(player.getUniqueId(), name);
        player.openInventory(inventory);
    }

    private void claimKit(Player player, String name) {
        String kitName = key(name);

        ConfigurationSection kit =
                kits.getConfigurationSection("kits." + kitName);

        if (kit == null) {
            player.sendMessage("Kit doesn't exist.");
            return;
        }

        boolean bypass = isAdmin(player);

        long cooldown = kit.getLong("cooldown", 0);
        long last = cooldowns.getLong(
                player.getUniqueId() + "." + kitName, 0);

        long remaining =
                cooldown - ((System.currentTimeMillis() - last) / 1000);

        if (!bypass && remaining > 0) {
            player.sendMessage("Wait " + remaining +
                    " seconds before claiming again.");
            return;
        }

        double price = kit.getDouble("price", 0);

        if (!bypass && price > 0) {
            player.sendMessage(
                    "This kit requires an economy plugin. Payment is not configured yet.");
            return;
        }

        List<?> items = kit.getList("items", Collections.emptyList());

        for (Object object : items) {
            if (object instanceof ItemStack item &&
                    item.getType() != Material.AIR) {
                player.getInventory().addItem(item.clone());
            }
        }

        List<?> armor = kit.getList("armor", Collections.emptyList());

        ItemStack[] armorContents = new ItemStack[4];

        for (int i = 0; i < Math.min(4, armor.size()); i++) {
            if (armor.get(i) instanceof ItemStack item) {
                armorContents[i] = item.clone();
            }
        }

        player.getInventory().setArmorContents(armorContents);

        Object offhand = kit.get("offhand");

        if (offhand instanceof ItemStack item) {
            player.getInventory().setItemInOffHand(item.clone());
        }

        if (!bypass) {
            cooldowns.set(
                    player.getUniqueId() + "." + kitName,
                    System.currentTimeMillis());
        }

        saveFiles();

        player.sendMessage(ChatColor.GREEN +
                "You claimed the " + name + " kit!");
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        String title = event.getView().getTitle();

        if (title.equals(MENU)) {
            event.setCancelled(true);

            String name = menuSlots
                    .getOrDefault(player.getUniqueId(), Collections.emptyMap())
                    .get(event.getRawSlot());

            if (name != null) openPreview(player, name);
        }

        if (title.startsWith(PREVIEW)) {
            event.setCancelled(true);

            if (event.getRawSlot() == 49) {
                String name = previewing.get(player.getUniqueId());

                if (name != null) {
                    player.closeInventory();
                    claimKit(player, name);
                }
            }
        }
    }
}
