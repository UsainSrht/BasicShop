package me.usainsrht.basicshop.hook;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import me.usainsrht.basicshop.BasicShop;
import me.usainsrht.basicshop.analytics.TopSellersEngine;
import me.usainsrht.basicshop.analytics.model.TopSellerItem;
import me.usainsrht.basicshop.api.ShopAPI;
import me.usainsrht.basicshop.api.model.ShopCategory;
import me.usainsrht.basicshop.api.model.ShopItem;
import me.usainsrht.connect.api.UpexerConnectAPI;
import me.usainsrht.connect.api.data.DataException;
import me.usainsrht.connect.api.data.DataProvider;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;

/**
 * Reports top sellers and every shop item price to UpexerConnect.
 * Only this class touches the UpexerConnect API, so BasicShop loads without it.
 */
final class UpexerConnectHook {

    private UpexerConnectHook() {}

    static void register(BasicShop plugin) {
        UpexerConnectAPI api = UpexerConnectAPI.get();
        String owner = plugin.getName();
        TopSellersEngine engine = plugin.getTopSellersEngine();
        ShopAPI shop = plugin.getShopAPI();

        reg(plugin, api, "shop.categories",
                "Shop categories with their items: [{id, name, icon, items:[{id, material, buy, sell}]}]",
                List.of(), 300, q -> {
                    JsonArray out = new JsonArray();
                    for (ShopCategory c : shop.getCategories()) {
                        JsonObject co = new JsonObject();
                        co.addProperty("id", c.getId());
                        co.addProperty("name", plain(c.getDisplayName()));
                        co.addProperty("icon", c.getIconMaterial().name().toLowerCase(Locale.ROOT));
                        JsonArray items = new JsonArray();
                        for (ShopItem item : c.getItems()) {
                            JsonObject o = new JsonObject();
                            o.addProperty("id", item.getId());
                            o.addProperty("material", item.getMaterial().name().toLowerCase(Locale.ROOT));
                            price(o, "buy", item.getBuyPrice());
                            price(o, "sell", item.getSellPrice());
                            items.add(o);
                        }
                        co.add("items", items);
                        out.add(co);
                    }
                    return out;
                });

        reg(plugin, api, "shop.prices",
                "Flat list of shop item prices, optionally for one category: [{id, material, buy, sell, category}]",
                List.of("category"), 300, q -> {
                    String wanted = q.string("category");
                    boolean filter = wanted != null && !wanted.isBlank();
                    JsonArray out = new JsonArray();
                    boolean found = !filter;
                    for (ShopCategory c : shop.getCategories()) {
                        if (filter) {
                            if (!c.getId().equalsIgnoreCase(wanted.trim())) continue;
                            found = true;
                        }
                        for (ShopItem item : c.getItems()) out.add(itemJson(item, c));
                    }
                    if (!found) throw DataException.notFound("Unknown shop category");
                    return out;
                });

        reg(plugin, api, "shop.item",
                "One shop item: {id, material, buy, sell, category}",
                List.of("id"), 300, q -> {
                    String id = q.require("id").trim().toLowerCase(Locale.ROOT);
                    ShopItem item = shop.getItem(id).orElseThrow(() -> DataException.notFound("Unknown shop item"));
                    return itemJson(item, shop.getCategoryForItem(item).orElse(null));
                });

        reg(plugin, api, "shop.topsellers",
                "Best selling shop items with units sold and profit",
                List.of("limit"), 60, q -> {
                    int limit = q.integer("limit", 10, 1, 100);
                    JsonArray items = new JsonArray();
                    for (TopSellerItem t : engine.getTopSellers()) {
                        if (items.size() >= limit) break;
                        JsonObject o = new JsonObject();
                        o.addProperty("rank", t.rank());
                        o.addProperty("item", t.itemId());
                        o.addProperty("material", t.material().name().toLowerCase(Locale.ROOT));
                        o.addProperty("category", t.categoryId());
                        o.addProperty("unitsSold", t.unitsSold());
                        o.addProperty("profit", t.totalProfit());
                        o.addProperty("transactions", t.transactionCount());
                        items.add(o);
                    }
                    JsonObject out = new JsonObject();
                    out.add("items", items);
                    return out;
                });

        reg(plugin, api, "shop.allprices",
                "Buy and sell price of every shop item (null = that direction is disabled)",
                List.of(), 300, q -> {
                    JsonArray items = new JsonArray();
                    for (ShopCategory c : shop.getCategories()) {
                        for (ShopItem item : c.getItems()) {
                            JsonObject o = new JsonObject();
                            o.addProperty("id", item.getId());
                            o.addProperty("material", item.getMaterial().name().toLowerCase(Locale.ROOT));
                            o.addProperty("category", c.getId());
                            price(o, "buy", item.getBuyPrice());
                            price(o, "sell", item.getSellPrice());
                            items.add(o);
                        }
                    }
                    JsonObject out = new JsonObject();
                    out.add("items", items);
                    return out;
                });
    }

    static void unregister(BasicShop plugin) {
        UpexerConnectAPI.get().unregisterAllData(plugin.getName());
    }

    /** Registers one id; a duplicate or malformed id is logged and skipped, never fatal. */
    private static void reg(BasicShop plugin, UpexerConnectAPI api, String id, String description,
                            List<String> params, int cacheSeconds, DataProvider provider) {
        try {
            api.registerData(plugin.getName(), id, description, params, cacheSeconds, provider);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Could not register UpexerConnect data '" + id + "': " + e.getMessage());
        }
    }

    private static JsonObject itemJson(ShopItem item, ShopCategory category) {
        JsonObject o = new JsonObject();
        o.addProperty("id", item.getId());
        o.addProperty("material", item.getMaterial().name().toLowerCase(Locale.ROOT));
        price(o, "buy", item.getBuyPrice());
        price(o, "sell", item.getSellPrice());
        if (category != null) o.addProperty("category", category.getId());
        else o.add("category", JsonNull.INSTANCE);
        return o;
    }

    private static String plain(String miniMessage) {
        return PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(miniMessage));
    }

    private static void price(JsonObject o, String key, OptionalDouble p) {
        if (p.isPresent()) o.addProperty(key, p.getAsDouble());
        else o.add(key, JsonNull.INSTANCE);
    }
}
