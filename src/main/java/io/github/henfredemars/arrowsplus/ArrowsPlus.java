package io.github.henfredemars.arrowsplus;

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
    private static final int WATER_BREATHING_NORMAL_SECONDS = 44;
    private static final int WATER_BREATHING_LONG_SECONDS = 120;
    private static final int TICKS_PER_SECOND = 20;

    // Hits recorded in ProjectileHitEvent, waiting for the matching vanilla
    // EntityPotionEffectEvent (cause ARROW) fired for the same entity.
    private final Map<UUID, Integer> pendingDurations = new HashMap<>();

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
        Integer seconds = durationSecondsFor(arrow.getBasePotionType());
        if (seconds == null) {
            return;
        }
        pendingDurations.put(target.getUniqueId(), seconds * TICKS_PER_SECOND);
        // The hit is only relevant within the current tick; drop it afterwards
        // so an entity that is immune or never receives the effect leaves no state.
        Bukkit.getScheduler().runTask(this, () -> pendingDurations.remove(target.getUniqueId()));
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
        if (newEffect == null || newEffect.getType() != PotionEffectType.WATER_BREATHING) {
            return;
        }
        Integer ticks = pendingDurations.remove(event.getEntity().getUniqueId());
        if (ticks == null) {
            return;
        }
        event.setCancelled(true);
        // Not ambient, with particles and icon, to match a vanilla arrow effect.
        event.getEntity().addPotionEffect(new PotionEffect(
                PotionEffectType.WATER_BREATHING, ticks, newEffect.getAmplifier(), false, true, true));
    }

    /** Returns the balanced duration for a base potion type, or null if it is not rebalanced. */
    private static Integer durationSecondsFor(PotionType type) {
        if (type == PotionType.WATER_BREATHING) {
            return WATER_BREATHING_NORMAL_SECONDS;
        }
        if (type == PotionType.LONG_WATER_BREATHING) {
            return WATER_BREATHING_LONG_SECONDS;
        }
        return null;
    }
}
