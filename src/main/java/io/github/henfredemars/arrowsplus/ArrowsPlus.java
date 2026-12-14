package io.github.henfredemars.arrowsplus;

import static java.util.Map.entry;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.persistence.PersistentDataType;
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

    // Flat health change per hit, in HP, for player-shot healing and harming arrows.
    // Positive heals (undead take it as damage); negative harms (undead are healed).
    private static final Map<PotionType, Double> FLAT_HP = Map.of(
            PotionType.HEALING, 4.0,
            PotionType.STRONG_HEALING, 8.0,
            PotionType.HARMING, -4.0,
            PotionType.STRONG_HARMING, -8.0);

    // Hits recorded in ProjectileHitEvent, waiting for the matching vanilla
    // EntityPotionEffectEvent (cause ARROW) fired for the same entity.
    private final Map<UUID, Balance> pendingHits = new HashMap<>();

    // Stores a flat-HP arrow's amount on the arrow itself, so it survives launch
    // to hit without any per-arrow map that could leak.
    private final NamespacedKey flatHpKey = new NamespacedKey(this, "flat-hp");

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ArrowsPlus enabled.");
    }

    /**
     * Healing and harming are instant effects, which vanilla applies without an
     * EntityPotionEffectEvent. So we record the flat amount on the arrow and swap its
     * base type to Water (no effect). Then only our flat change applies.
     */
    @EventHandler
    public void onArrowLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        Double flatHp = FLAT_HP.get(arrow.getBasePotionType());
        if (flatHp == null) {
            return;
        }
        arrow.getPersistentDataContainer().set(flatHpKey, PersistentDataType.DOUBLE, flatHp);
        arrow.setBasePotionType(PotionType.WATER);
    }

    /** Cancels the arrow's own damage for flat-HP arrows, so they only heal or harm. */
    @EventHandler
    public void onArrowDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        if (arrow.getPersistentDataContainer().has(flatHpKey)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        Double flatHp = arrow.getPersistentDataContainer().get(flatHpKey, PersistentDataType.DOUBLE);
        if (flatHp != null) {
            if (event.getHitEntity() instanceof LivingEntity target) {
                applyFlatHealth(target, flatHp);
            }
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

    /**
     * Changes health by a flat amount, capped at max health. Undead are the reverse:
     * a positive amount is damage and a negative one is healing.
     */
    private void applyFlatHealth(LivingEntity target, double flatHp) {
        boolean undead = Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType());
        double change = undead ? -flatHp : flatHp;
        AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        double newHealth = Math.min(maxHealth.getValue(), target.getHealth() + change);
        target.setHealth(Math.max(0, newHealth));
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
