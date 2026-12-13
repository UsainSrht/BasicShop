package me.usainsrht.basicshop.hook;

import me.usainsrht.basicshop.BasicShop;
import me.usainsrht.basicshop.api.event.ShopPostTransactionEvent;
import me.usainsrht.basicshop.api.model.TransactionType;
import me.usainsrht.ujobs.api.UJobsAPI;
import me.usainsrht.ujobs.models.Action;
import me.usainsrht.ujobs.models.Job;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Feeds shop transactions to UJobs through the custom actions {@code shop_sell} and {@code shop_buy}.
 *
 * <p>The economist job is configured in UJobs' own jobs.yml. If jobs.yml defines {@code economist}, it is used as is.
 * Only when it does not, a default economist job is registered as an addon.
 *
 * <p>Both actions get the constant value {@code volume} and an amount equal to the transaction total in cents,
 * so rewards in jobs.yml are per cent of money volume (0.001 exp = 0.1 exp per $1).
 *
 * <p>Only this class touches the UJobs API, so BasicShop loads without UJobs.
 */
final class UJobsHook implements Listener {

    static final String JOB_ID = "economist";
    private static final String VALUE = "volume";

    private final UJobsAPI api;
    private final Action sellAction;
    private final Action buyAction;

    private UJobsHook(UJobsAPI api) {
        this.api = api;
        this.sellAction = api.registerAction(Action.custom("shop_sell", "<gray>Sell in shop</gray>"));
        this.buyAction = api.registerAction(Action.custom("shop_buy", "<gray>Buy from shop</gray>"));
    }

    static UJobsHook register(BasicShop plugin) {
        UJobsHook hook = new UJobsHook(UJobsAPI.get());
        UJobsAPI api = hook.api;

        if (api.hasJob(JOB_ID)) {
            plugin.getLogger().info("UJobs jobs.yml defines '" + JOB_ID + "', using it as configured.");
        } else {
            api.registerJob(plugin, Job.builder()
                    .id(JOB_ID)
                    .name(MiniMessage.miniMessage().deserialize("<gradient:#FFD700:#FF8C00>Economist"))
                    .icon(Material.GOLD_INGOT)
                    .build());
            api.addActionToJob(plugin, JOB_ID, hook.sellAction, VALUE, new Job.ActionReward(0.001, 0));
            api.addActionToJob(plugin, JOB_ID, hook.buyAction, VALUE, new Job.ActionReward(0.0005, 0));
            plugin.getLogger().info("No '" + JOB_ID + "' in UJobs jobs.yml, registered the default job.");
        }

        plugin.getServer().getPluginManager().registerEvents(hook, plugin);
        return hook;
    }

    static void unregister(BasicShop plugin, UJobsHook hook) {
        org.bukkit.event.HandlerList.unregisterAll(hook);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onShopTransaction(ShopPostTransactionEvent e) {
        Action action = e.getType() == TransactionType.SELL ? sellAction : buyAction;
        int cents = (int) Math.min(Integer.MAX_VALUE, Math.round(e.getTotalPrice() * 100));
        api.processAction(e.getPlayer(), action, VALUE, cents);
    }
}
