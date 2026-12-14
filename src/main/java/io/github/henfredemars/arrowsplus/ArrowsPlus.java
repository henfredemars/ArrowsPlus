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

    // Player-shot healing arrows deal no damage. Vanilla's instant heal still applies,
    // and nothing needs refunding.
    private static final double HEALING_ARROW_DAMAGE = 0.0;

    private static final Set<PotionType> HARMING_TYPES = Set.of(
            PotionType.HARMING, PotionType.STRONG_HARMING);

    // Health a player-shot healing arrow restores (or, for undead, removes).
    private static final Map<PotionType, Double> HEALING_HP = Map.of(
            PotionType.HEALING, 4.0,
            PotionType.STRONG_HEALING, 8.0);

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

    // Shooters whose healing arrows hit this tick. Vanilla's thorns reflect the
    // arrow's hit back at the shooter in the same tick, so their thorns damage is cancelled.
    private final Set<UUID> healingShooters = new HashSet<>();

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
            event.setDamage(HEALING_ARROW_DAMAGE);
        }
    }

    /**
     * Player-shot harming arrows. Living targets take the physical damage plus vanilla's
     * harming, unchanged. Undead take no physical damage, and vanilla's harming heals them.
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

    /**
     * Undead take the arrow's physical damage plus the heal amount as damage. Vanilla's
     * instant effect also acts on undead, but its amount is not known here. So the health
     * before the hit is recorded, and on the next tick health is set to
     * before - (arrow damage + heal amount). This gives the right total either way.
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
