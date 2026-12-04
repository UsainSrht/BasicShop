package me.usainsrht.basicshop.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.inventory.ClickType;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * Parsed wrapper around config.yml — global toggles, player messages, and click actions.
 */
public final class MainConfig {

    public enum ActionType { BUY, SELL }

    public record ClickAction(ActionType type, int amount) {}

    public record NavButtonConfig(int slot, Material material, String name, List<String> lore) {}
    public record FillerConfig(boolean enabled, Material material, String name, boolean hideTooltip) {}
    public record CategoryGuiConfig(int rows, String pageFormat, NavButtonConfig backButton, NavButtonConfig prevButton, NavButtonConfig nextButton, FillerConfig filler) {
        public CategoryGuiConfig(String pageFormat, NavButtonConfig backButton, NavButtonConfig prevButton, NavButtonConfig nextButton, FillerConfig filler) {
            this(6, pageFormat, backButton, prevButton, nextButton, filler);
        }
    }

    public record TopSellersSettings(int amount, int days, int updateIntervalMinutes, String defaultView) {}
    public record WebAnalyticsSettings(String uploadUrl, String secretToken, int expirationHours) {
        public int expirationDays() {
            return (int) Math.ceil(expirationHours / 24.0);
        }
    }
    public record AnalyticsSettings(boolean enabled, TopSellersSettings topSellers, WebAnalyticsSettings web) {}

    /**
     * Holds the configured root command name, its aliases, and all sub-command names.
     *
     * @param root               The root command label (e.g. {@code "shop"}).
     * @param aliases            Extra aliases for the root command.
     * @param subcommands        Map of logical key → configured sub-command name.
     *                           Keys: {@code help}, {@code reload}, {@code quicksell},
     *                           {@code quicksell-hand}, {@code quicksell-inventory}.
     * @param quicksellAliases   Extra aliases for the quicksell root command.
     */
    public record CommandsConfig(String root, List<String> aliases, Map<String, String> subcommands, List<String> quicksellAliases) {
        /** Convenience getter — returns the configured sub-command name or the key itself as fallback. */
        public String sub(String key) {
            return subcommands.getOrDefault(key, key);
        }
    }

    private final boolean buyingEnabled;
    private final boolean sellingEnabled;
    private final boolean sellCustomNamedItems;
    private final boolean bazaarStockCustomNamedItems;
    private final boolean bazaarOrderCustomNamedItems;
    private final String disabledText;
    private final String numberFormatPattern;
    private final boolean modernItemListing;

    // Item display template
    private final String itemDisplayName;
    private final List<String> itemDisplayLore;

    // Per-click actions
    private final Map<ClickType, ClickAction> clickActions;

    // Category GUI nav buttons + filler
    private final CategoryGuiConfig categoryGuiConfig;

    // Command names
    private final CommandsConfig commandsConfig;

    // Analytics settings
    private final AnalyticsSettings analyticsSettings;

    public MainConfig(FileConfiguration cfg) {
        this.buyingEnabled       = cfg.getBoolean("global.buying-enabled",      true);
        this.sellingEnabled      = cfg.getBoolean("global.selling-enabled",     true);
        this.sellCustomNamedItems        = cfg.getBoolean("shop.sell_custom_named_items", false);
        this.bazaarStockCustomNamedItems = cfg.getBoolean("shop.bazaar.stock_custom_named_items", true);
        this.bazaarOrderCustomNamedItems = cfg.getBoolean("shop.bazaar.order_custom_named_items", true);
        this.disabledText        = cfg.getString("global.disabled-text",        "<red>Disabled");
        this.numberFormatPattern = cfg.getString("global.number-format",        "#,##0.00");
        this.modernItemListing   = cfg.getBoolean("global.modern-item-listing", true);

        ConfigurationSection itemDisplay = cfg.getConfigurationSection("item-display");
        this.itemDisplayName = itemDisplay != null
                ? itemDisplay.getString("name", "<green>\u25A0 <item>")
                : "<green>\u25A0 <item>";
        List<String> loreCfg = itemDisplay != null ? itemDisplay.getStringList("lore") : new ArrayList<>();
        this.itemDisplayLore = Collections.unmodifiableList(loreCfg);

        // Default actions
        Map<ClickType, ClickAction> actions = new EnumMap<>(ClickType.class);
        actions.put(ClickType.LEFT,        new ClickAction(ActionType.SELL, 1));
        actions.put(ClickType.SHIFT_LEFT,  new ClickAction(ActionType.SELL, 64));
        actions.put(ClickType.RIGHT,       new ClickAction(ActionType.BUY,  1));
        actions.put(ClickType.SHIFT_RIGHT, new ClickAction(ActionType.BUY,  64));
        actions.put(ClickType.DROP,        new ClickAction(ActionType.SELL, -1));

        ConfigurationSection actionsCfg = cfg.getConfigurationSection("actions");
        if (actionsCfg != null) {
            Map<String, ClickType> keyMap = Map.of(
                    "left-click",        ClickType.LEFT,
                    "shift-left-click",  ClickType.SHIFT_LEFT,
                    "right-click",       ClickType.RIGHT,
                    "shift-right-click", ClickType.SHIFT_RIGHT,
                    "drop-key",          ClickType.DROP
            );
            for (Map.Entry<String, ClickType> entry : keyMap.entrySet()) {
                ConfigurationSection sub = actionsCfg.getConfigurationSection(entry.getKey());
                if (sub == null) continue;
                String actionStr = sub.getString("action", "sell");
                ActionType type = "buy".equalsIgnoreCase(actionStr) ? ActionType.BUY : ActionType.SELL;
                String amountStr = sub.getString("amount", "1");
                int amount = "all".equalsIgnoreCase(amountStr) ? -1 : Integer.parseInt(amountStr);
                actions.put(entry.getValue(), new ClickAction(type, amount));
            }
        }
        this.clickActions = Collections.unmodifiableMap(actions);

        ConfigurationSection catGuiSec = cfg.getConfigurationSection("category-gui");
        this.categoryGuiConfig = parseCategoryGuiConfig(catGuiSec);

        ConfigurationSection cmdSec = cfg.getConfigurationSection("commands");
        this.commandsConfig = parseCommandsConfig(cmdSec);

        ConfigurationSection analyticsSec = cfg.getConfigurationSection("analytics");
        this.analyticsSettings = parseAnalyticsSettings(analyticsSec);
    }

    private static CategoryGuiConfig parseCategoryGuiConfig(ConfigurationSection sec) {
        String pageFormat = sec != null ? sec.getString("page-format", " <gray>(<page>/<total>)") : " <gray>(<page>/<total>)";
        NavButtonConfig back = parseNavButton(
                sec != null ? sec.getConfigurationSection("back-button") : null,
                48, Material.BARRIER, "<gray>\u2717 Back to Categories");
        NavButtonConfig prev = parseNavButton(
                sec != null ? sec.getConfigurationSection("prev-button") : null,
                45, Material.ARROW, "<gray>\u2190 Previous Page");
        NavButtonConfig next = parseNavButton(
                sec != null ? sec.getConfigurationSection("next-button") : null,
                53, Material.ARROW, "<gray>Next Page \u2192");
        ConfigurationSection fs = sec != null ? sec.getConfigurationSection("filler") : null;
        boolean fillerEnabled     = fs == null || fs.getBoolean("enabled", true);
        Material fillerMat        = parseMat(fs != null ? fs.getString("material") : null, Material.GRAY_STAINED_GLASS_PANE);
        String fillerName         = fs != null ? fs.getString("name", " ") : " ";
        boolean fillerHideTooltip = fs == null || fs.getBoolean("hide-tooltip", true);
        int rows = sec != null ? sec.getInt("rows", 6) : 6;
        rows = Math.max(1, Math.min(6, rows));
        return new CategoryGuiConfig(rows, pageFormat, back, prev, next, new FillerConfig(fillerEnabled, fillerMat, fillerName, fillerHideTooltip));
    }

    private static NavButtonConfig parseNavButton(ConfigurationSection sec, int defaultSlot, Material defaultMat, String defaultName) {
        int slot        = sec != null ? sec.getInt("slot", defaultSlot) : defaultSlot;
        Material mat    = parseMat(sec != null ? sec.getString("material") : null, defaultMat);
        String name     = sec != null ? sec.getString("name", defaultName) : defaultName;
        List<String> lore = sec != null ? sec.getStringList("lore") : Collections.emptyList();
        return new NavButtonConfig(slot, mat, name, lore);
    }

    private static Material parseMat(String name, Material fallback) {
        if (name == null) return fallback;
        Material mat = Material.matchMaterial(name.toUpperCase());
        return mat != null ? mat : fallback;
    }

    private static CommandsConfig parseCommandsConfig(ConfigurationSection sec) {
        String root = sec != null ? sec.getString("root", "shop") : "shop";
        List<String> aliases = sec != null ? sec.getStringList("aliases") : List.of("bs", "basicshop");
        if (aliases.isEmpty()) aliases = List.of("bs", "basicshop");

        Map<String, String> subs = new LinkedHashMap<>();
        ConfigurationSection subSec = sec != null ? sec.getConfigurationSection("subcommands") : null;
        List<String> quicksellAliases = subSec != null ? subSec.getStringList("quicksell-aliases") : Collections.emptyList();

        // Defaults
        subs.put("help",                "help");
        subs.put("reload",              "reload");
        subs.put("quicksell",           "quicksell");
        subs.put("quicksell-hand",      "hand");
        subs.put("quicksell-inventory", "inventory");
        subs.put("give",                "give");
        subs.put("top",                 "top");
        subs.put("admin",               "admin");
        if (subSec != null) {
            for (String key : subs.keySet()) {
                String val = subSec.getString(key);
                if (val != null && !val.isBlank()) subs.put(key, val);
            }
        }
        return new CommandsConfig(root, Collections.unmodifiableList(aliases), Collections.unmodifiableMap(subs), Collections.unmodifiableList(quicksellAliases));
    }

    private static AnalyticsSettings parseAnalyticsSettings(ConfigurationSection sec) {
        boolean enabled = sec == null || sec.getBoolean("enabled", true);

        ConfigurationSection topSec = sec != null ? sec.getConfigurationSection("top-sellers") : null;
        int amount = topSec != null ? Math.max(1, topSec.getInt("amount", 10)) : 10;
        int days = topSec != null ? Math.max(1, topSec.getInt("days", 7)) : 7;
        int interval = topSec != null ? Math.max(1, topSec.getInt("update-interval-minutes", 60)) : 60;
        String view = topSec != null ? topSec.getString("default-view", "chat") : "chat";
        TopSellersSettings topSettings = new TopSellersSettings(amount, days, interval, view);

        ConfigurationSection webSec = sec != null ? sec.getConfigurationSection("web") : null;
        String uploadUrl = webSec != null ? webSec.getString("upload-url", "") : "";
        String secretToken = webSec != null ? webSec.getString("secret-token", "") : "";
        int expHours = 1;
        if (webSec != null) {
            if (webSec.contains("expiration-hours")) {
                expHours = Math.max(1, webSec.getInt("expiration-hours", 1));
            } else if (webSec.contains("expiration-days")) {
                expHours = Math.max(1, webSec.getInt("expiration-days", 1) * 24);
            }
        }
        WebAnalyticsSettings webSettings = new WebAnalyticsSettings(uploadUrl, secretToken, expHours);

        return new AnalyticsSettings(enabled, topSettings, webSettings);
    }

    public boolean isBuyingEnabled()     { return buyingEnabled; }
    public boolean isSellingEnabled()    { return sellingEnabled; }
    /** Whether items with a custom display name may be sold to the shop. */
    public boolean isSellCustomNamedItems()        { return sellCustomNamedItems; }
    /** Whether the bazaar staff may add custom-named items as listing stock. */
    public boolean isBazaarStockCustomNamedItems() { return bazaarStockCustomNamedItems; }
    /** Whether the bazaar staff may deliver custom-named items to orders. */
    public boolean isBazaarOrderCustomNamedItems() { return bazaarOrderCustomNamedItems; }
    public String getDisabledText()      { return disabledText; }
    public boolean isModernItemListing() { return modernItemListing; }

    public String formatPrice(double price) {
        try {
            return new DecimalFormat(numberFormatPattern).format(price);
        } catch (IllegalArgumentException e) {
            return String.format("%.2f", price);
        }
    }

    /** Compact price with 3 significant digits: 1.57M, 869k, 12.3k, 950. */
    public String formatCompactPrice(double price) {
        String[] suffixes = {"", "k", "M", "B", "T"};
        double abs = Math.abs(price);
        int idx = 0;
        while (idx < suffixes.length - 1 && Math.round(abs * 100 / Math.pow(1000, idx)) / 100.0 >= 999.5) idx++;
        if (idx == 0 && abs < 1000) {
            return formatPrice(price);
        }
        double scaled = abs / Math.pow(1000, idx);
        int decimals = scaled >= 100 ? 0 : scaled >= 10 ? 1 : 2;
        String s = new java.math.BigDecimal(scaled).setScale(decimals, java.math.RoundingMode.HALF_UP).toPlainString();
        if (decimals > 0) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return (price < 0 ? "-" : "") + s + suffixes[idx];
    }

    public String getItemDisplayName()                    { return itemDisplayName; }
    public List<String> getItemDisplayLore()              { return itemDisplayLore; }
    public Map<ClickType, ClickAction> getClickActions()         { return clickActions; }
    public CategoryGuiConfig getCategoryGuiConfig()               { return categoryGuiConfig; }
    public CommandsConfig getCommandsConfig()                     { return commandsConfig; }
    public AnalyticsSettings getAnalyticsSettings()               { return analyticsSettings; }
}
