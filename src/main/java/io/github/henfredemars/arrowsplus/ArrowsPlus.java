package io.github.henfredemars.arrowsplus;

import static java.util.Map.entry;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public final class ArrowsPlus extends JavaPlugin implements Listener {

    // Balance constants, in ticks (20 per second). See AGENTS.md "Balance changes".
    // Normal is 60 s. Long is 60 s scaled by the previous 120:44 ratio: 60 x 120/44 = 163.6 s.
    private static final int NORMAL_TICKS = 60 * 20;
    private static final int LONG_TICKS = 3273;
    // Regeneration: 15 s, long scaled by the same 120:44 ratio: 15 x 120/44 = 40.9 s.
    private static final int REGEN_NORMAL_TICKS = 15 * 20;
    private static final int REGEN_LONG_TICKS = 818;

    /** The effect a tipped arrow applies and how long it lasts, in ticks. */
    private record Balance(PotionEffectType effect, int ticks) {}

    // Base potion type of a player-shot arrow -> its rebalanced effect.
    private static final Map<PotionType, Balance> BALANCE = Map.ofEntries(
            entry(PotionType.WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, NORMAL_TICKS)),
            entry(PotionType.LONG_WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, LONG_TICKS)),
            entry(PotionType.NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, NORMAL_TICKS)),
            entry(PotionType.LONG_NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, LONG_TICKS)),
            entry(PotionType.INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, NORMAL_TICKS)),
            entry(PotionType.LONG_INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, LONG_TICKS)),
            entry(PotionType.LEAPING, new Balance(PotionEffectType.JUMP_BOOST, NORMAL_TICKS)),
            entry(PotionType.LONG_LEAPING, new Balance(PotionEffectType.JUMP_BOOST, LONG_TICKS)),
            entry(PotionType.FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, NORMAL_TICKS)),
            entry(PotionType.LONG_FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, LONG_TICKS)),
            entry(PotionType.SWIFTNESS, new Balance(PotionEffectType.SPEED, NORMAL_TICKS)),
            entry(PotionType.LONG_SWIFTNESS, new Balance(PotionEffectType.SPEED, LONG_TICKS)),
            entry(PotionType.REGENERATION, new Balance(PotionEffectType.REGENERATION, REGEN_NORMAL_TICKS)),
            entry(PotionType.LONG_REGENERATION, new Balance(PotionEffectType.REGENERATION, REGEN_LONG_TICKS)));

    // Player-shot healing arrows deal this much damage, so the hit registers and
    // vanilla's instant heal applies. The damage is then given back on the next tick.
    private static final double HEALING_ARROW_DAMAGE = 1.0;

    private static final Set<PotionType> HEALING_TYPES = Set.of(
            PotionType.HEALING, PotionType.STRONG_HEALING);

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

    /** True for a healing arrow shot by a player. The base type is untouched. */
    private static boolean isPlayerShotHealingArrow(Entity damager) {
        return damager instanceof Arrow arrow
                && arrow.getShooter() instanceof Player
                && HEALING_TYPES.contains(arrow.getBasePotionType());
    }

    /** Lowers the arrow's damage to one point, so the hit still counts as a hit. */
    @EventHandler
    public void onHealingArrowDamage(EntityDamageByEntityEvent event) {
        if (!isPlayerShotHealingArrow(event.getDamager())) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity)) {
            return;
        }
        event.setDamage(HEALING_ARROW_DAMAGE);
    }

    /**
     * Gives back the damage the arrow actually did (after armor), so the net change
     * is only vanilla's heal. Vanilla's damage is applied after this event, so the
     * refund runs on the next tick.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHealingArrowDamageDone(EntityDamageByEntityEvent event) {
        if (!isPlayerShotHealingArrow(event.getDamager())) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        double taken = event.getFinalDamage();
        if (taken <= 0) {
            return;
        }
        Bukkit.getScheduler().runTask(this, () -> refund(target, taken));
    }

    private static void refund(LivingEntity target, double amount) {
        if (!target.isValid() || target.isDead() || target.getHealth() <= 0) {
            return;
        }
        AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        target.setHealth(Math.min(maxHealth.getValue(), target.getHealth() + amount));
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
                balance.ticks(),
                newEffect.getAmplifier(),
                false, true, true));
    }
}
