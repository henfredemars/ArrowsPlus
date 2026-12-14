package io.github.henfredemars.arrowsplus;

import static java.util.Map.entry;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public final class ArrowsPlus extends JavaPlugin implements Listener {

    // Durations, in ticks (20 per second). Numbers are documented in the README.
    private static final int NORMAL_TICKS = 60 * 20;
    private static final int LONG_TICKS = 3273;           // 60 s x 120/44
    private static final int REGEN_NORMAL_TICKS = 15 * 20;
    private static final int REGEN_LONG_TICKS = 818;      // 15 s x 120/44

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

    // Health a player-shot healing arrow restores (for undead, it is removed).
    private static final Map<PotionType, Double> HEALING_HP = Map.of(
            PotionType.HEALING, 4.0,
            PotionType.STRONG_HEALING, 8.0);

    private static final Set<PotionType> HARMING_TYPES = Set.of(
            PotionType.HARMING, PotionType.STRONG_HARMING);

    // Why this map exists: when a tipped arrow hits, vanilla applies its effect and
    // fires EntityPotionEffectEvent (cause ARROW) with only the effect and the target.
    // It does not say which arrow caused it or what its base potion type was, so the
    // effect alone is not enough to pick our duration. ProjectileHitEvent does say
    // which arrow hit, so we store the balance for that target here, and when the
    // matching vanilla event arrives we cancel it and apply ours. The entry is also
    // checked against the effect type, so unrelated effects on the same target are
    // left alone. It is cleared on the next tick, so a target that never gets the
    // effect (for example, an immune one) does not leave a stale entry.
    private final Map<UUID, Balance> pendingHits = new HashMap<>();

    // Shooters whose healing arrows hit this tick. Vanilla's thorns reflect the hit
    // back at the shooter in the same tick, so that thorns damage must be cancelled.
    private final Set<UUID> healingShooters = new HashSet<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ArrowsPlus enabled.");
    }

    /** Records a duration arrow's hit, so the matching vanilla effect can be replaced. */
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

        // Player shot arrow at something still alive...

        Balance balance = BALANCE.get(arrow.getBasePotionType());
        if (balance == null) {
            return;
        }

        // Schedule the effect
        pendingHits.put(target.getUniqueId(), balance);
        // Only relevant within this tick. Drop it afterwards so an entity that is
        // immune, or never receives the effect, leaves no state behind.
        Bukkit.getScheduler().runTask(this, () -> pendingHits.remove(target.getUniqueId()));
    }

    /** Replaces vanilla's arrow effect with the rebalanced duration. */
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

    /**
     * Player-shot healing arrows. Living targets take no damage, so only vanilla's heal
     * applies. Undead keep the arrow's damage; see onUndeadHealingArrow.
     */
    @EventHandler
    public void onHealingArrowDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player shooter)) {
            return;
        }
        if (!HEALING_HP.containsKey(arrow.getBasePotionType())) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        healingShooters.add(shooter.getUniqueId());
        Bukkit.getScheduler().runTask(this, () -> healingShooters.remove(shooter.getUniqueId()));
        if (!Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())) {
            event.setDamage(0);
        }
    }

    /**
     * Undead take the arrow's physical damage plus the heal amount as damage. Vanilla's
     * instant effect also acts on undead, but its amount is not known here. So the health
     * before the hit is recorded, and on the next tick health is set to
     * before - (arrow damage + heal amount). This gives the right total either way.
     *
     * Why MONITOR: it runs after every other handler, so getFinalDamage() already
     * includes armor, resistance and other plugins' changes. MONITOR is meant for
     * reading the final result, and this handler only reads it, then schedules a
     * change. Why ignoreCancelled: if another plugin cancelled the damage, no hit
     * happened, so there must be no health change.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUndeadHealingArrow(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        Double heal = HEALING_HP.get(arrow.getBasePotionType());
        if (heal == null) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())) {
            return;
        }
        double before = target.getHealth();
        double desired = event.getFinalDamage() + heal;
        Bukkit.getScheduler().runTask(this, () -> {
            if (!target.isValid() || target.isDead()) {
                return;
            }
            AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth == null) {
                return;
            }
            target.setHealth(Math.max(0, Math.min(maxHealth.getValue(), before - desired)));
        });
    }

    /**
     * Player-shot harming arrows. Living targets take the physical damage plus vanilla's
     * harming, unchanged. Undead take no physical damage, so vanilla's harming heals them.
     */
    @EventHandler
    public void onHarmingArrowDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        if (!HARMING_TYPES.contains(arrow.getBasePotionType())) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())) {
            event.setDamage(0);
        }
    }

    /** Cancels thorns damage to a player whose healing arrow just hit. */
    @EventHandler
    public void onThornsDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.THORNS) {
            return;
        }
        if (event.getEntity() instanceof Player shooter && healingShooters.contains(shooter.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
