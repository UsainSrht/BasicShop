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

        api.registerData(owner, "shop.topsellers",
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

        api.registerData(owner, "shop.allprices",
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

    private static void price(JsonObject o, String key, OptionalDouble p) {
        if (p.isPresent()) o.addProperty(key, p.getAsDouble());
        else o.add(key, JsonNull.INSTANCE);
    }
}
