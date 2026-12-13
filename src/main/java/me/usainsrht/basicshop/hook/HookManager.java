package me.usainsrht.basicshop.hook;

import me.usainsrht.basicshop.analytics.TopSellersEngine;
import me.usainsrht.basicshop.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/**
 * Manages soft-dependency integrations such as PlaceholderAPI and MiniPlaceholders.
 */
public final class HookManager {

    private final Plugin plugin;
    private final ConfigManager configManager;
    private final TopSellersEngine topSellersEngine;

    private boolean upexerConnectRegistered;
    private UJobsHook uJobsHook;
    private BasicShopPAPIExpansion papiExpansion;
    private BasicShopMiniPlaceholdersExpansion miniPlaceholdersExpansion;

    public HookManager(Plugin plugin, ConfigManager configManager, TopSellersEngine topSellersEngine) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.topSellersEngine = topSellersEngine;
    }

    public void registerHooks() {
        // UpexerConnect (website data)
        if (Bukkit.getPluginManager().isPluginEnabled("UpexerConnect") && plugin instanceof me.usainsrht.basicshop.BasicShop shop) {
            try {
                UpexerConnectHook.register(shop);
                upexerConnectRegistered = true;
                plugin.getLogger().info("Registered shop data with UpexerConnect.");
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Failed to register UpexerConnect data", t);
            }
        }

        // UJobs (economist job addon)
        if (Bukkit.getPluginManager().isPluginEnabled("UJobs") && plugin instanceof me.usainsrht.basicshop.BasicShop shop) {
            try {
                uJobsHook = UJobsHook.register(shop);
                if (uJobsHook != null) plugin.getLogger().info("Registered the economist job with UJobs.");
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Failed to register UJobs economist job", t);
            }
        }

        // PlaceholderAPI
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                papiExpansion = new BasicShopPAPIExpansion(plugin, configManager, topSellersEngine);
                if (papiExpansion.register()) {
                    plugin.getLogger().info("Successfully hooked into PlaceholderAPI.");
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Failed to register PlaceholderAPI expansion", t);
            }
        }

        // MiniPlaceholders v3
        if (Bukkit.getPluginManager().isPluginEnabled("MiniPlaceholders")) {
            try {
                miniPlaceholdersExpansion = new BasicShopMiniPlaceholdersExpansion(plugin, configManager, topSellersEngine);
                miniPlaceholdersExpansion.register();
                plugin.getLogger().info("Successfully hooked into MiniPlaceholders v3.");
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Failed to register MiniPlaceholders expansion", t);
            }
        }
    }

    public void unregisterHooks() {
        if (uJobsHook != null && plugin instanceof me.usainsrht.basicshop.BasicShop shop) {
            try {
                UJobsHook.unregister(shop, uJobsHook);
            } catch (Throwable ignored) {}
            uJobsHook = null;
        }
        if (upexerConnectRegistered && plugin instanceof me.usainsrht.basicshop.BasicShop shop) {
            try {
                UpexerConnectHook.unregister(shop);
            } catch (Throwable ignored) {}
            upexerConnectRegistered = false;
        }
        if (papiExpansion != null) {
            try {
                papiExpansion.unregister();
            } catch (Throwable ignored) {}
            papiExpansion = null;
        }
        if (miniPlaceholdersExpansion != null) {
            try {
                miniPlaceholdersExpansion.unregister();
            } catch (Throwable ignored) {}
            miniPlaceholdersExpansion = null;
        }
    }
}
