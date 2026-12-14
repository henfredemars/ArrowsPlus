package io.github.henfredemars.arrowsplus;

import static java.util.Map.entry;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public final class ArrowsPlus extends JavaPlugin implements Listener {

    // Balance constants. Durations are in seconds; converted to ticks below.
    // See AGENTS.md "Balance changes".
    private static final int NORMAL_SECONDS = 44;
    private static final int LONG_SECONDS = 120;
    private static final int TICKS_PER_SECOND = 20;

    /** The effect a tipped arrow applies and how long it lasts, in seconds. */
    private record Balance(PotionEffectType effect, int seconds) {}

    // Base potion type of a player-shot arrow -> its rebalanced effect.
    private static final Map<PotionType, Balance> BALANCE = Map.ofEntries(
            entry(PotionType.WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, NORMAL_SECONDS)),
            entry(PotionType.LONG_WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, LONG_SECONDS)),
            entry(PotionType.NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, NORMAL_SECONDS)),
            entry(PotionType.LONG_NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, LONG_SECONDS)),
            entry(PotionType.INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, NORMAL_SECONDS)),
            entry(PotionType.LONG_INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, LONG_SECONDS)),
            entry(PotionType.LEAPING, new Balance(PotionEffectType.JUMP_BOOST, NORMAL_SECONDS)),
            entry(PotionType.LONG_LEAPING, new Balance(PotionEffectType.JUMP_BOOST, LONG_SECONDS)),
            entry(PotionType.FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, NORMAL_SECONDS)),
            entry(PotionType.LONG_FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, LONG_SECONDS)),
            entry(PotionType.SWIFTNESS, new Balance(PotionEffectType.SPEED, NORMAL_SECONDS)),
            entry(PotionType.LONG_SWIFTNESS, new Balance(PotionEffectType.SPEED, LONG_SECONDS)));

    // Hits recorded in ProjectileHitEvent, waiting for the matching vanilla
    // EntityPotionEffectEvent (cause ARROW) fired for the same entity.
    private final Map<UUID, Balance> pendingHits = new HashMap<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ArrowsPlus enabled.");
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        if (!(event.getHitEntity() instanceof LivingEntity target)) {
            return;
        }
        Balance balance = BALANCE.get(arrow.getBasePotionType());
        if (balance == null) {
            return;
        }
        pendingHits.put(target.getUniqueId(), balance);
        // The hit is only relevant within the current tick; drop it afterwards
        // so an entity that is immune or never receives the effect leaves no state.
        Bukkit.getScheduler().runTask(this, () -> pendingHits.remove(target.getUniqueId()));
    }

    @EventHandler
    public void onArrowEffect(EntityPotionEffectEvent event) {
        if (event.getCause() != EntityPotionEffectEvent.Cause.ARROW) {
            return;
        }
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action != EntityPotionEffectEvent.Action.ADDED
                && action != EntityPotionEffectEvent.Action.CHANGED) {
            return;
        }
        PotionEffect newEffect = event.getNewEffect();
        if (newEffect == null) {
            return;
        }
        Balance balance = pendingHits.get(event.getEntity().getUniqueId());
        if (balance == null || newEffect.getType() != balance.effect()) {
            return;
        }
        pendingHits.remove(event.getEntity().getUniqueId());
        event.setCancelled(true);
        // Not ambient, with particles and icon, to match a vanilla arrow effect.
        event.getEntity().addPotionEffect(new PotionEffect(
                balance.effect(),
                balance.seconds() * TICKS_PER_SECOND,
                newEffect.getAmplifier(),
                false, true, true));
    }
}
