package io.github.henfredemars.arrowsplus;

import static java.util.Map.entry;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

public final class ArrowsPlus extends JavaPlugin implements Listener {

    // Durations in ticks (20 per second). The values are documented in the README.
    // Long variants use vanilla's 120:44 long-to-normal ratio on their base, except
    // Regeneration, which is capped at 2x its base because the 120:44 version is too strong.
    private static final int NORMAL_TICKS = 60 * 20;
    private static final int LONG_TICKS = 3273;               // 163.6 s
    private static final int REGEN_NORMAL_TICKS = 15 * 20;
    private static final int REGEN_LONG_TICKS = 30 * 20;      // 30 s
    private static final int BOOSTED_NORMAL_TICKS = 120 * 20; // Water Breathing, Night Vision, Slow Falling
    private static final int BOOSTED_LONG_TICKS = 6546;       // 327.3 s
    private static final int LEAPING_NORMAL_TICKS = 300 * 20;
    private static final int LEAPING_LONG_TICKS = 16364;      // 818.2 s

    // Extra base damage for player-shot crossbow arrows (healing arrows excluded).
    private static final double CROSSBOW_BONUS_DAMAGE = 3.0;

    // Easter egg (deliberately undocumented in the README): plain arrows shot by this
    // player leave a chicken where they land. Matched exactly, including case.
    private static final String EASTER_EGG_PLAYER = "SamSamBerger";

    /** The effect a tipped arrow applies and how long it lasts, in ticks. */
    private record Balance(PotionEffectType effect, int ticks) {}

    // Base potion type of a player-shot arrow -> its rebalanced effect. Slowness and
    // Turtle Master keep vanilla durations on purpose. Luck is not craftable in
    // survival, so it is not listed.
    private static final Map<PotionType, Balance> BALANCE = Map.ofEntries(
            entry(PotionType.WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, BOOSTED_NORMAL_TICKS)),
            entry(PotionType.LONG_WATER_BREATHING, new Balance(PotionEffectType.WATER_BREATHING, BOOSTED_LONG_TICKS)),
            entry(PotionType.NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, BOOSTED_NORMAL_TICKS)),
            entry(PotionType.LONG_NIGHT_VISION, new Balance(PotionEffectType.NIGHT_VISION, BOOSTED_LONG_TICKS)),
            entry(PotionType.INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, NORMAL_TICKS)),
            entry(PotionType.LONG_INVISIBILITY, new Balance(PotionEffectType.INVISIBILITY, LONG_TICKS)),
            entry(PotionType.LEAPING, new Balance(PotionEffectType.JUMP_BOOST, LEAPING_NORMAL_TICKS)),
            entry(PotionType.LONG_LEAPING, new Balance(PotionEffectType.JUMP_BOOST, LEAPING_LONG_TICKS)),
            entry(PotionType.FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, NORMAL_TICKS)),
            entry(PotionType.LONG_FIRE_RESISTANCE, new Balance(PotionEffectType.FIRE_RESISTANCE, LONG_TICKS)),
            entry(PotionType.SWIFTNESS, new Balance(PotionEffectType.SPEED, NORMAL_TICKS)),
            entry(PotionType.LONG_SWIFTNESS, new Balance(PotionEffectType.SPEED, LONG_TICKS)),
            entry(PotionType.REGENERATION, new Balance(PotionEffectType.REGENERATION, REGEN_NORMAL_TICKS)),
            entry(PotionType.LONG_REGENERATION, new Balance(PotionEffectType.REGENERATION, REGEN_LONG_TICKS)),
            entry(PotionType.POISON, new Balance(PotionEffectType.POISON, NORMAL_TICKS)),
            entry(PotionType.LONG_POISON, new Balance(PotionEffectType.POISON, LONG_TICKS)),
            entry(PotionType.STRENGTH, new Balance(PotionEffectType.STRENGTH, NORMAL_TICKS)),
            entry(PotionType.LONG_STRENGTH, new Balance(PotionEffectType.STRENGTH, LONG_TICKS)),
            entry(PotionType.WEAKNESS, new Balance(PotionEffectType.WEAKNESS, NORMAL_TICKS)),
            entry(PotionType.LONG_WEAKNESS, new Balance(PotionEffectType.WEAKNESS, LONG_TICKS)),
            entry(PotionType.SLOW_FALLING, new Balance(PotionEffectType.SLOW_FALLING, BOOSTED_NORMAL_TICKS)),
            entry(PotionType.LONG_SLOW_FALLING, new Balance(PotionEffectType.SLOW_FALLING, BOOSTED_LONG_TICKS)));

    // Health a player-shot healing arrow restores (for undead, it is removed).
    private static final Map<PotionType, Double> HEALING_HP = Map.of(
            PotionType.HEALING, 4.0,
            PotionType.STRONG_HEALING, 8.0);

    private static final Set<PotionType> HARMING_TYPES = Set.of(
            PotionType.HARMING, PotionType.STRONG_HARMING);

    // When a tipped arrow hits, vanilla applies its effect and fires
    // EntityPotionEffectEvent (cause ARROW), but that event does not say which arrow
    // caused it. ProjectileHitEvent does, so the hit's balance is stored per target
    // here. When the matching vanilla event arrives, it is cancelled and ours applies.
    // The effect type is checked too, so unrelated effects are left alone. The entry
    // is cleared on the next tick, so a target that never gets the effect (e.g. an
    // immune one) leaves no stale entry.
    private final Map<UUID, Balance> pendingHits = new HashMap<>();

    // Shooters whose healing arrows hit this tick. Vanilla's thorns reflect the hit
    // back at the shooter in the same tick, so that thorns damage must be cancelled.
    private final Set<UUID> healingShooters = new HashSet<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ArrowsPlus enabled.");
    }

    /**
     * Adds bonus base damage to player-shot crossbow arrows. Healing arrows are skipped,
     * since they do no damage to living targets and must not start doing any.
     */
    @EventHandler
    public void onCrossbowLaunch(ProjectileLaunchEvent event) {
        // Fires for every projectile, so check the cheap, selective things first.
        if (!(event.getEntity() instanceof AbstractArrow arrow) || !arrow.isShotFromCrossbow()) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        if (arrow instanceof Arrow tipped && HEALING_HP.containsKey(tipped.getBasePotionType())) {
            return;
        }
        arrow.setDamage(arrow.getDamage() + CROSSBOW_BONUS_DAMAGE);
    }

    /** Records a rebalanced tipped arrow's hit, so the matching vanilla effect can be replaced. */
    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        // Most hits are on blocks, so the living-target check comes before the shooter lookup.
        if (!(event.getHitEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        Balance balance = BALANCE.get(arrow.getBasePotionType());
        if (balance == null) {
            return;
        }

        UUID id = target.getUniqueId();
        pendingHits.put(id, balance);
        // Only needed within this tick; clearing it afterwards stops stale state.
        Bukkit.getScheduler().runTask(this, () -> pendingHits.remove(id));
    }

    /** Replaces vanilla's arrow effect with the rebalanced duration. */
    @EventHandler
    public void onArrowEffect(EntityPotionEffectEvent event) {
        if (event.getCause() != EntityPotionEffectEvent.Cause.ARROW) {
            return;
        }
        // Usually nothing is pending, so bail out before reading the rest of the event.
        UUID id = event.getEntity().getUniqueId();
        Balance balance = pendingHits.get(id);
        if (balance == null) {
            return;
        }
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action != EntityPotionEffectEvent.Action.ADDED
                && action != EntityPotionEffectEvent.Action.CHANGED) {
            return;
        }
        PotionEffect newEffect = event.getNewEffect();
        if (newEffect == null || newEffect.getType() != balance.effect()) {
            return;
        }

        pendingHits.remove(id);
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
        if (!HEALING_HP.containsKey(arrow.getBasePotionType())) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player shooter)) {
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
        Double heal = HEALING_HP.get(arrow.getBasePotionType());
        if (heal == null) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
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
        if (!HARMING_TYPES.contains(arrow.getBasePotionType())) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())) {
            event.setDamage(0);
        }
    }

    /**
     * Easter egg: a plain arrow shot by one particular player leaves a chicken where it
     * lands. The chicken is spawned when the hit is resolved, so this arrow cannot hurt it.
     */
    @EventHandler
    public void onEasterEggArrow(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player shooter) || !EASTER_EGG_PLAYER.equals(shooter.getName())) {
            return;
        }
        PotionType base = arrow.getBasePotionType();
        // Plain arrows report WATER (or null); a mundane tipped arrow has no effect either.
        boolean plain = (base == null || base == PotionType.WATER || base == PotionType.MUNDANE)
                && arrow.getCustomEffects().isEmpty();
        if (!plain) {
            return;
        }

        Location landing = arrow.getLocation();
        if (event.getHitBlock() != null && event.getHitBlockFace() != null) {
            // The arrow's point is inside the block it hit, so spawn in the air beside it.
            landing = event.getHitBlock().getRelative(event.getHitBlockFace()).getLocation().add(0.5, 0, 0.5);
        }
        arrow.getWorld().spawnEntity(landing, EntityType.CHICKEN);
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
