package net.masik.morearmortrims.paper;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.CreakingHeart;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.NamespacedKey;
import net.kyori.adventure.text.Component;

/**
 * Paper-side compatibility layer. The resource/data packs hold the original model and trim data;
 * this plugin creates authentic-looking template stacks and injects the original loot sources.
 * Vanilla carrier IDs are unavoidable on a plugin-only Paper server: Bukkit plugins cannot add
 * arbitrary new vanilla item registry IDs. The custom item_model and PDC identify each template.
 */
public final class MoreArmorTrimsPaper extends JavaPlugin implements Listener {
    private static final Map<String, Spec> SPECS = new LinkedHashMap<>();
    private NamespacedKey pdcTemplate;
    private final Random random = new Random();

    private record Spec(String carrier, String copyMaterial, String rarity) {}
    static {
        SPECS.put("storm",    new Spec("ECHO_SHARD", "SANDSTONE", "EPIC"));
        SPECS.put("ram",      new Spec("PHANTOM_MEMBRANE", "COBBLESTONE", "RARE"));
        SPECS.put("myth",     new Spec("NAUTILUS_SHELL", "MOSSY_COBBLESTONE", "RARE"));
        SPECS.put("greed",    new Spec("PRISMARINE_CRYSTALS", "RED_SANDSTONE", "UNCOMMON"));
        SPECS.put("beast",    new Spec("RABBIT_FOOT", "MOSSY_COBBLESTONE", "UNCOMMON"));
        SPECS.put("fever",    new Spec("GHAST_TEAR", "NETHERRACK", "UNCOMMON"));
        SPECS.put("wraith",   new Spec("NETHER_STAR", "SOUL_SOIL", "EPIC"));
        SPECS.put("nihility", new Spec("AMETHYST_SHARD", "COBBLED_DEEPSLATE", "RARE"));
        SPECS.put("horizon",  new Spec("HEART_OF_THE_SEA", "COBBLESTONE", "UNCOMMON"));
        SPECS.put("origin",   new Spec("SNIFFER_EGG", "MOSS_BLOCK", "RARE"));
        SPECS.put("twilight", new Spec("SHULKER_SHELL", "COBBLESTONE", "RARE"));
        SPECS.put("parasite", new Spec("DRAGON_BREATH", "OBSIDIAN", "RARE"));
        SPECS.put("witness",  new Spec("RESIN_CLUMP", "RESIN_BLOCK", "RARE"));
    }

    @Override public void onEnable() {
        pdcTemplate = new NamespacedKey(this, "template");
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("Loaded 13 More Armor Trims templates. Install matching datapack and resource pack.");
    }

    private ItemStack template(String id) {
        Spec s = SPECS.get(id);
        if (s == null) return null;
        ItemStack item = new ItemStack(Material.valueOf(s.carrier()), 1);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("more_armor_trims", id + "_armor_trim_smithing_template"));
        meta.itemName(Component.translatable("item.more_armor_trims." + id + "_armor_trim_smithing_template"));
        meta.setRarity(ItemRarity.valueOf(s.rarity()));
        meta.setMaxStackSize(64);
        meta.getPersistentDataContainer().set(pdcTemplate, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isTemplate(ItemStack item, String id) {
        if (item == null || item.getType() != Material.valueOf(SPECS.get(id).carrier())) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.getItemModel() == null) return false;
        NamespacedKey expectedModel = new NamespacedKey("more_armor_trims", id + "_armor_trim_smithing_template");
        String marker = meta.getPersistentDataContainer().get(pdcTemplate, PersistentDataType.STRING);
        return expectedModel.equals(meta.getItemModel()) && id.equals(marker);
    }

    private boolean isTemplate(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        for (String id : SPECS.keySet()) if (isTemplate(item, id)) return true;
        return false;
    }

    private void drop(Location at, String id) {
        ItemStack stack = template(id);
        if (stack != null && at != null && at.getWorld() != null) at.getWorld().dropItemNaturally(at, stack);
    }

    private boolean roll(double chance) { return random.nextDouble() < chance; }
    private boolean badlands(Biome b) {
        return b == Biome.BADLANDS || b == Biome.ERODED_BADLANDS || b == Biome.WOODED_BADLANDS;
    }

    // Sniffer digging produces one of these two vanilla items. This event-based
    // hook avoids polling every entity in every world and only rolls on a real dig drop.
    private boolean isSnifferDiggingLoot(Material type) {
        return type == Material.TORCHFLOWER_SEEDS || type == Material.PITCHER_POD;
    }

    // Original Fabric LootTableEvents targets, adapted to Paper's LootGenerateEvent.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        String key = e.getLootTable().getKey().toString();
        Location loc = e.getLootContext().getLocation();
        if (loc == null || loc.getWorld() == null) return;
        World w = loc.getWorld();
        switch (key) {
            case "minecraft:chests/igloo_chest" -> { if (roll(0.15)) e.getLoot().add(template("beast")); }
            case "minecraft:chests/ruined_portal" -> { if (w.getEnvironment() == World.Environment.NETHER && roll(0.10)) e.getLoot().add(template("fever")); }
            case "minecraft:chests/abandoned_mineshaft" -> { if (badlands(loc.getBlock().getBiome()) && roll(0.10)) e.getLoot().add(template("greed")); }
            case "minecraft:archaeology/ocean_ruin_cold" -> { if (roll(0.05)) e.getLoot().add(template("horizon")); }
                        default -> { }
        }
    }

    // Nihility: 10% chance when a player breaks an Overworld spawner in Survival.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!e.isDropItems()) return;
        if (b.getType() == Material.SPAWNER && b.getWorld().getEnvironment() == World.Environment.NORMAL
                && e.getPlayer().getGameMode() == GameMode.SURVIVAL && roll(0.10)) {
            drop(b.getLocation().add(0.5, 0.5, 0.5), "nihility");
        }
        if (b.getType() == Material.CREAKING_HEART && b.getBlockData() instanceof CreakingHeart heart
                && heart.isNatural() && b.getWorld().getTime() >= 13000 && b.getWorld().getTime() <= 23000
                && e.getPlayer().getGameMode() == GameMode.SURVIVAL
                && !e.getPlayer().getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)
                && roll(0.10)) {
            drop(b.getLocation().add(0.5, 0.5, 0.5), "witness");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead instanceof Wither && dead.getKiller() != null && dead.getLocation().getBlock().getBiome() == Biome.SOUL_SAND_VALLEY) {
            e.getDrops().add(template("wraith"));
        }
        if ((dead instanceof Evoker || dead instanceof Ravager) && dead.getKiller() != null) {
            boolean evokerRidingRavager = dead.getPassengers().stream().anyMatch(p -> p instanceof Evoker)
                    || dead.getVehicle() instanceof Ravager && dead instanceof Evoker;
            if (evokerRidingRavager) e.getDrops().add(template("ram"));
        }
        if (dead instanceof Endermite) {
            EntityDamageByEntityEvent last = null;
            if (dead.getLastDamageCause() instanceof EntityDamageByEntityEvent d) last = d;
            if (last != null && last.getDamager() instanceof Enderman && roll(0.20)) e.getDrops().add(template("parasite"));
        }
    }

    // Origin: roll only when a Sniffer actually drops a digging reward in either old-growth taiga.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSnifferDiggingDrop(EntityDropItemEvent e) {
        if (!(e.getEntity() instanceof Sniffer)) return;
        ItemStack stack = e.getItemDrop().getItemStack();
        if (!isSnifferDiggingLoot(stack.getType())) return;
        Biome biome = e.getEntity().getLocation().getBlock().getBiome();
        if ((biome == Biome.OLD_GROWTH_PINE_TAIGA || biome == Biome.OLD_GROWTH_SPRUCE_TAIGA)
                && roll(0.10)) {
            drop(e.getItemDrop().getLocation(), "origin");
        }
    }

    // Cat morning gifts are limited to the vanilla gift item pool.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCatGift(EntityDropItemEvent e) {
        if (!(e.getEntity() instanceof Cat) || !roll(0.05)) return;
        Material type = e.getItemDrop().getItemStack().getType();
        boolean gift = type == Material.RABBIT_HIDE || type == Material.RABBIT_FOOT
                || type == Material.STRING || type == Material.ROTTEN_FLESH
                || type == Material.FEATHER || type == Material.CHICKEN
                || type == Material.PHANTOM_MEMBRANE;
        if (gift) drop(e.getItemDrop().getLocation(), "twilight");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH || !e.getPlayer().getWorld().isThundering()
                || !(e.getCaught() instanceof Item caught)) return;
        Material caughtType = caught.getItemStack().getType();
        boolean treasure = caughtType == Material.ENCHANTED_BOOK || caughtType == Material.BOW
                || caughtType == Material.FISHING_ROD || caughtType == Material.NAME_TAG
                || caughtType == Material.NAUTILUS_SHELL || caughtType == Material.SADDLE;
        // The source adds a weight-3 entry to the treasure pool; this approximates its relative weight.
        if (treasure && roll(0.10)) drop(caught.getLocation(), "storm");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTrader(CreatureSpawnEvent e) {
        if (!(e.getEntity() instanceof WanderingTrader trader) || !roll(0.05)) return;
        Bukkit.getScheduler().runTask(this, () -> {
            if (!trader.isValid()) return;
            List<MerchantRecipe> recipes = new ArrayList<>(trader.getRecipes());
            MerchantRecipe myth = new MerchantRecipe(template("myth"), 2);
            myth.addIngredient(new ItemStack(Material.EMERALD, 15));
            myth.setPriceMultiplier(0.05f);
            recipes.add(myth);
            trader.setRecipes(recipes);
        });
    }

    // Guard the vanilla-carrier workaround: ordinary carrier items cannot masquerade as templates.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSmith(SmithItemEvent e) {
        if (e.getView().getTopInventory() instanceof SmithingInventory inv) {
            ItemStack in = inv.getInputTemplate();
            if (in == null || in.getType().isAir()) return;
            for (String id : SPECS.keySet()) {
                if (in.getType() == Material.valueOf(SPECS.get(id).carrier()) && !isTemplate(in, id)) {
                    e.setCancelled(true); return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getRecipe() instanceof Keyed keyed)) return;
        NamespacedKey key = keyed.getKey();
        if (!key.getNamespace().equals("more_armor_trims")) return;
        String id = key.getKey();
        if (id.endsWith("_smithing_trim")) return;
        for (String templateId : SPECS.keySet()) {
            if (id.equals(templateId + "_armor_trim_smithing_template")) {
                ItemStack[] matrix = e.getInventory().getMatrix();
                if (matrix.length < 2 || !isTemplate(matrix[1], templateId)) e.setCancelled(true);
                return;
            }
        }
    }
}
