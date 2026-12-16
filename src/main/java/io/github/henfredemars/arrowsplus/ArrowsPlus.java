package io.github.henfredemars.arrowsplus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

public final class ArrowsPlus extends JavaPlugin implements Listener {

    // Extra base damage for player-shot crossbow arrows (healing arrows excluded).
    private static final double CROSSBOW_BONUS_DAMAGE = 3.0;

    // Easter egg (deliberately undocumented in the README): plain arrows shot by this
    // player leave a chicken where they land. Matched exactly, including case.
    private static final String EASTER_EGG_PLAYER = "SamSamBerger";

    private static final Set<PotionType> HEALING_TYPES = Set.of(
            PotionType.HEALING, PotionType.STRONG_HEALING);

    private static final Set<PotionType> HARMING_TYPES = Set.of(
            PotionType.HARMING, PotionType.STRONG_HARMING);

    private Map<PotionType, BalanceTable.Balance> balance;

    // Protected healing hits this tick: shooter UUID -> living, non-undead victims
    // whose physical damage was zeroed. Thorns damage does not identify the arrow, so
    // this lets us cancel only thorns from those victims. Only one cleanup task is
    // queued at a time, and it runs at the start of the next tick.
    private final Map<UUID, Set<UUID>> healingVictims = new HashMap<>();
    private boolean healingVictimsCleanupScheduled;

    @Override
    public void onEnable() {
        balance = BalanceTable.resolve();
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
        if (!(arrow.getShooter() instanceof Entity shooter) || !PlayerShots.isPlayerShot(shooter)) {
            return;
        }
        if (arrow instanceof Arrow tipped && isHealingArrow(tipped)) {
            return;
        }
        arrow.setDamage(arrow.getDamage() + CROSSBOW_BONUS_DAMAGE);
    }

    /**
     * Applies a rebalanced tipped arrow's effect directly on hit. This does not depend on
     * vanilla's later arrow-effect event, so piercing arrows and several arrows hitting
     * one target in the same tick each apply their own effect. Vanilla's later, shorter
     * effect cannot shorten ours because of the duration invariant on BALANCE.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) {
            return;
        }
        // Most hits are on blocks, so the living-target check comes before the shooter lookup.
        if (!(event.getHitEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Entity shooter) || !PlayerShots.isPlayerShot(shooter)) {
            return;
        }
        PotionType base = arrow.getBasePotionType();
        if (base == null) {
            return;
        }
        BalanceTable.Balance entry = balance.get(base);
        if (entry == null) {
            return;
        }

        // Not ambient, with particles and icon, to match a vanilla arrow effect.
        target.addPotionEffect(new PotionEffect(
                entry.effect(), entry.ticks(), entry.amplifier(), false, true, true));
    }

    /**
     * Player-shot healing arrows. Living, non-undead targets take no physical damage,
     * are not ignited or knocked back (see the combust and push handlers), and only
     * vanilla's heal applies. Undead targets keep the full vanilla behavior.
     */
    @EventHandler
    public void onHealingArrowDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        if (!isHealingArrow(arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Entity shooter) || !PlayerShots.isPlayerShot(shooter)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())) {
            return;
        }

        event.setDamage(0);
        recordHealingVictim(shooter.getUniqueId(), target.getUniqueId());
    }

    /** Removes the arrow's Flame ignition from a living target that is being healed. */
    @EventHandler(ignoreCancelled = true)
    public void onHealingArrowCombust(EntityCombustByEntityEvent event) {
        if (!(event.getCombuster() instanceof Arrow arrow)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (isProtectedHealingHit(arrow, target)) {
            event.setCancelled(true);
        }
    }

    /** Removes Punch knockback from a living target that is being healed. */
    @EventHandler(ignoreCancelled = true)
    public void onHealingArrowPush(EntityPushedByEntityAttackEvent event) {
        if (!(event.getPushedBy() instanceof Arrow arrow)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (isProtectedHealingHit(arrow, target)) {
            event.setCancelled(true);
        }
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
        PotionType base = arrow.getBasePotionType();
        if (base == null || !HARMING_TYPES.contains(base)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Entity shooter) || !PlayerShots.isPlayerShot(shooter)) {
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

        Location landing = findChickenLanding(arrow.getLocation(), event.getHitBlock(), event.getHitBlockFace());
        if (landing == null) {
            return;
        }
        arrow.getWorld().spawnEntity(landing, EntityType.CHICKEN);
    }

    /**
     * Finds an air-filled spot for the chicken, trying beside the hit block face first,
     * then the arrow's own location and finally nearby blocks. Returns null if none is
     * available, so the chicken is never spawned inside a block.
     */
    private static Location findChickenLanding(Location arrowLocation, Block hitBlock, BlockFace hitFace) {
        if (hitBlock != null && hitFace != null) {
            Block candidate = hitBlock.getRelative(hitFace);
            for (int step = 0; step < 3; step++) {
                if (hasChickenSpace(candidate)) {
                    return blockCenter(candidate);
                }
                candidate = candidate.getRelative(hitFace);
            }
        }

        Block arrowBlock = arrowLocation.getBlock();
        if (hasChickenSpace(arrowBlock)) {
            return arrowLocation;
        }

        Block center = hitBlock != null ? hitBlock : arrowBlock;
        // Prefer nearby blocks and, at equal distance, blocks above over blocks below.
        for (int distance = 1; distance <= 12; distance++) {
            for (int dy = 2; dy >= -2; dy--) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (dx * dx + dy * dy + dz * dz != distance) {
                            continue;
                        }
                        Block candidate = center.getRelative(dx, dy, dz);
                        if (hasChickenSpace(candidate)) {
                            return blockCenter(candidate);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** A chicken needs an empty block for its body and another empty block for its head. */
    private static boolean hasChickenSpace(Block block) {
        return block.isEmpty() && block.getRelative(BlockFace.UP).isEmpty();
    }

    private static Location blockCenter(Block block) {
        return block.getLocation().add(0.5, 0, 0.5);
    }

    /**
     * Cancels thorns damage to a player only when it came from a living victim whose
     * physical damage was zeroed by that player's healing arrow this tick. Other thorns
     * damage in the same tick is left alone.
     */
    @EventHandler
    public void onThornsDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.THORNS) {
            return;
        }
        Entity shooter = event.getEntity();
        if (!PlayerShots.isPlayerShot(shooter)) {
            return;
        }
        Set<UUID> victims = healingVictims.get(shooter.getUniqueId());
        if (victims == null) {
            return;
        }

        Entity source = event.getDamageSource().getCausingEntity();
        if (source == null) {
            source = event.getDamageSource().getDirectEntity();
        }
        if (source != null && victims.contains(source.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** True for a player-shot Healing or Strong Healing arrow. */
    private static boolean isHealingArrow(Arrow arrow) {
        PotionType base = arrow.getBasePotionType();
        return base != null && HEALING_TYPES.contains(base);
    }

    /** True when this arrow hit is one this plugin protects from harmful side effects. */
    private static boolean isProtectedHealingHit(Arrow arrow, LivingEntity target) {
        return !Tag.ENTITY_TYPES_UNDEAD.isTagged(target.getType())
                && arrow.getShooter() instanceof Entity shooter
                && PlayerShots.isPlayerShot(shooter)
                && isHealingArrow(arrow);
    }

    /** Records a protected victim for this tick and arranges for the table to expire. */
    private void recordHealingVictim(UUID shooterId, UUID victimId) {
        healingVictims.computeIfAbsent(shooterId, ignored -> new HashSet<>()).add(victimId);
        if (!healingVictimsCleanupScheduled) {
            healingVictimsCleanupScheduled = true;
            Bukkit.getScheduler().runTask(this, () -> {
                healingVictims.clear();
                healingVictimsCleanupScheduled = false;
            });
        }
    }
}
