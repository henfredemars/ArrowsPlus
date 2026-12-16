package io.github.henfredemars.arrowsplus.harness;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * Black-box integration harness for ArrowsPlus. Runs inside a real Paper server started
 * by test.sh, spawns arrows programmatically and asserts observed server state.
 */
@SuppressWarnings("removal")
public final class TestHarnessPlugin extends JavaPlugin implements Listener {

    static final String TEST_PLAYER_TAG = "arrowsplus:test-player";
    static final int WAIT_TICKS = 12;
    static final int DURATION_MARGIN = 40;

    record BalanceCase(PotionType potion, PotionEffectType effect, int ticks, int amplifier,
                       double vanillaArrowTicks) {}

    private static final List<BalanceCase> BALANCE_CASES = List.of(
            new BalanceCase(PotionType.WATER_BREATHING, PotionEffectType.WATER_BREATHING, 2400, 0, 450),
            new BalanceCase(PotionType.LONG_WATER_BREATHING, PotionEffectType.WATER_BREATHING, 6546, 0, 1200),
            new BalanceCase(PotionType.NIGHT_VISION, PotionEffectType.NIGHT_VISION, 2400, 0, 450),
            new BalanceCase(PotionType.LONG_NIGHT_VISION, PotionEffectType.NIGHT_VISION, 6546, 0, 1200),
            new BalanceCase(PotionType.INVISIBILITY, PotionEffectType.INVISIBILITY, 1200, 0, 450),
            new BalanceCase(PotionType.LONG_INVISIBILITY, PotionEffectType.INVISIBILITY, 3273, 0, 1200),
            new BalanceCase(PotionType.LEAPING, PotionEffectType.JUMP_BOOST, 6000, 0, 450),
            new BalanceCase(PotionType.LONG_LEAPING, PotionEffectType.JUMP_BOOST, 16364, 0, 1200),
            new BalanceCase(PotionType.STRONG_LEAPING, PotionEffectType.JUMP_BOOST, 3000, 1, 225),
            new BalanceCase(PotionType.FIRE_RESISTANCE, PotionEffectType.FIRE_RESISTANCE, 1200, 0, 450),
            new BalanceCase(PotionType.LONG_FIRE_RESISTANCE, PotionEffectType.FIRE_RESISTANCE, 3273, 0, 1200),
            new BalanceCase(PotionType.SWIFTNESS, PotionEffectType.SPEED, 1200, 0, 450),
            new BalanceCase(PotionType.LONG_SWIFTNESS, PotionEffectType.SPEED, 3273, 0, 1200),
            new BalanceCase(PotionType.STRONG_SWIFTNESS, PotionEffectType.SPEED, 600, 1, 225),
            new BalanceCase(PotionType.REGENERATION, PotionEffectType.REGENERATION, 300, 0, 112.5),
            new BalanceCase(PotionType.LONG_REGENERATION, PotionEffectType.REGENERATION, 600, 0, 225),
            new BalanceCase(PotionType.STRONG_REGENERATION, PotionEffectType.REGENERATION, 150, 1, 56.25),
            new BalanceCase(PotionType.STRENGTH, PotionEffectType.STRENGTH, 1200, 0, 450),
            new BalanceCase(PotionType.LONG_STRENGTH, PotionEffectType.STRENGTH, 3273, 0, 1200),
            new BalanceCase(PotionType.STRONG_STRENGTH, PotionEffectType.STRENGTH, 600, 1, 225),
            new BalanceCase(PotionType.WEAKNESS, PotionEffectType.WEAKNESS, 1200, 0, 225),
            new BalanceCase(PotionType.LONG_WEAKNESS, PotionEffectType.WEAKNESS, 3273, 0, 600),
            new BalanceCase(PotionType.SLOW_FALLING, PotionEffectType.SLOW_FALLING, 2400, 0, 225),
            new BalanceCase(PotionType.LONG_SLOW_FALLING, PotionEffectType.SLOW_FALLING, 6546, 0, 600));

    private World world;
    private Location targetLoc;
    private ArmorStand playerStand;
    private ArmorStand mobStand;

    private final List<String> results = new ArrayList<>();
    private int passed;
    private int failed;
    private boolean finished;

    private final Map<UUID, Double> lastArrowDamage = new HashMap<>();
    private final Map<UUID, Boolean> lastArrowDamageCancelled = new HashMap<>();
    private final Map<UUID, Boolean> lastPushCancelled = new HashMap<>();
    private final Map<UUID, Boolean> lastCombustCancelled = new HashMap<>();

    private UUID thornsProbeTargetId;
    private boolean thornsProbeFromVictimCancelled;
    private boolean thornsProbeFromOtherCancelled;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        after(1, this::setupArena);
    }

    private void setupArena() {
        world = Bukkit.getWorlds().getFirst();
        world.addPluginChunkTicket(0, 0, this);
        world.setTime(18000);
        world.setStorm(false);
        world.setGameRule(org.bukkit.GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(org.bukkit.GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(org.bukkit.GameRule.DO_FIRE_TICK, false);

        // Keep the whole arena inside chunk (0,0), which is loaded at spawn; entities
        // in unloaded chunks do not tick.
        int groundY = world.getHighestBlockYAt(8, 8);
        for (int x = 1; x <= 15; x++) {
            for (int z = 1; z <= 15; z++) {
                world.getBlockAt(x, groundY, z).setType(Material.STONE);
                world.getBlockAt(x, groundY + 1, z).setType(Material.AIR);
                world.getBlockAt(x, groundY + 2, z).setType(Material.AIR);
            }
        }
        targetLoc = new Location(world, 8.5, groundY + 1, 8.5);
        playerStand = spawnStand(new Location(world, 13.5, groundY + 1, 13.5), true);
        mobStand = spawnStand(new Location(world, 3.5, groundY + 1, 13.5), false);

        log("Arena ready at " + targetLoc + " (Paper " + Bukkit.getVersion() + ")");
        runBalanceCase(0);
    }

    private ArmorStand spawnStand(Location location, boolean tagged) {
        ArmorStand stand = world.spawn(location, ArmorStand.class,
                CreatureSpawnEvent.SpawnReason.CUSTOM, false, e -> {
                    e.setGravity(false);
                    e.setInvulnerable(true);
                    e.setSilent(true);
                    e.setPersistent(false);
                    e.setVisible(false);
                });
        if (tagged) {
            stand.addScoreboardTag(TEST_PLAYER_TAG);
        }
        return stand;
    }

    // ---------------------------------------------------------------------
    // Scenarios
    // ---------------------------------------------------------------------

    private void runBalanceCase(int index) {
        if (index >= BALANCE_CASES.size()) {
            runPlainCases(0);
            return;
        }
        BalanceCase c = BALANCE_CASES.get(index);
        Villager target = spawnTarget(Villager.class, 50.0);
        Arrow arrow = spawnArrowAtTarget(c.potion(), playerStand, 1.0, 0, 0);
        after(WAIT_TICKS, () -> {
            PotionEffect effect = target.getPotionEffect(c.effect());
            if (effect == null) {
                fail("balance " + c.potion(), "expected effect " + c.effect() + " was not applied");
            } else {
                boolean amplifierOk = effect.getAmplifier() == c.amplifier();
                boolean durationOk = effect.getDuration() <= c.ticks()
                        && effect.getDuration() >= c.ticks() - DURATION_MARGIN;
                boolean beatsVanilla = effect.getDuration() > c.vanillaArrowTicks();
                if (amplifierOk && durationOk && beatsVanilla) {
                    pass("balance " + c.potion() + " -> " + effect.getDuration() + " ticks amp "
                            + effect.getAmplifier());
                } else {
                    fail("balance " + c.potion(), "got duration=" + effect.getDuration()
                            + " amp=" + effect.getAmplifier() + "; expected ~" + c.ticks()
                            + " amp=" + c.amplifier() + " and > vanilla " + c.vanillaArrowTicks());
                }
            }
            cleanup(target, arrow);
            after(1, () -> runBalanceCase(index + 1));
        });
    }

    private void runPlainCases(int index) {
        PotionType[] types = {null, PotionType.WATER, PotionType.MUNDANE};
        if (index >= types.length) {
            runNonPlayerCases(0);
            return;
        }
        Villager target = spawnTarget(Villager.class, 50.0);
        Arrow arrow = spawnArrowAtTarget(types[index], playerStand, 1.0, 0, 0);
        String name = "plain arrow " + (types[index] == null ? "default/null" : types[index]);
        after(WAIT_TICKS, () -> {
            if (target.getActivePotionEffects().isEmpty()) {
                pass(name + " applied no effect");
            } else {
                fail(name, "unexpected effects " + target.getActivePotionEffects());
            }
            cleanup(target, arrow);
            after(1, () -> runPlainCases(index + 1));
        });
    }

    private void runNonPlayerCases(int index) {
        if (index == 0) {
            // Untagged shooter, a timed balance potion: must stay at vanilla arrow duration.
            Villager target = spawnTarget(Villager.class, 50.0);
            Arrow arrow = spawnArrowAtTarget(PotionType.SWIFTNESS, mobStand, 1.0, 0, 0);
            after(WAIT_TICKS, () -> {
                PotionEffect effect = target.getPotionEffect(PotionEffectType.SPEED);
                if (effect == null) {
                    fail("non-player swiftness", "vanilla effect missing");
                } else if (effect.getDuration() > 400 && effect.getDuration() <= 460
                        && effect.getAmplifier() == 0) {
                    pass("non-player swiftness stays vanilla (" + effect.getDuration() + " ticks)");
                } else {
                    fail("non-player swiftness", "expected vanilla ~450 ticks amp 0, got "
                            + effect.getDuration() + " amp " + effect.getAmplifier());
                }
                cleanup(target, arrow);
                after(1, () -> runNonPlayerCases(1));
            });
        } else if (index == 1) {
            // Player-like tagged shooter with an unlisted potion type: untouched by plugin.
            Villager target = spawnTarget(Villager.class, 50.0);
            Arrow arrow = spawnArrowAtTarget(PotionType.POISON, playerStand, 1.0, 0, 0);
            after(WAIT_TICKS, () -> {
                PotionEffect effect = target.getPotionEffect(PotionEffectType.POISON);
                if (effect == null) {
                    fail("unlisted poison", "vanilla effect missing");
                } else if (effect.getDuration() <= 120 && effect.getDuration() > 80
                        && effect.getAmplifier() == 0) {
                    pass("unlisted poison stays vanilla (" + effect.getDuration() + " ticks)");
                } else {
                    fail("unlisted poison", "expected vanilla ~112 ticks amp 0, got "
                            + effect.getDuration() + " amp " + effect.getAmplifier());
                }
                cleanup(target, arrow);
                after(1, () -> runNonPlayerCases(2));
            });
        } else if (index == 2) {
            // Non-player healing arrow keeps physical damage and vanilla heal.
            Villager target = spawnTarget(Villager.class, 50.0);
            lastArrowDamage.remove(target.getUniqueId());
            Arrow arrow = spawnArrowAtTarget(PotionType.HEALING, mobStand, 2.0, 0, 0);
            after(WAIT_TICKS, () -> {
                double damage = lastArrowDamage.getOrDefault(target.getUniqueId(), -1.0);
                double health = target.getHealth();
                double expected = 50.0 - damage + 4.0;
                if (damage > 0.0 && Math.abs(health - expected) < 0.5) {
                    pass("non-player healing arrow stays vanilla (damage=" + damage
                            + ", health=" + health + ")");
                } else {
                    fail("non-player healing arrow", "expected positive physical damage plus heal ~"
                            + expected + "; got damage=" + damage + " health=" + health);
                }
                cleanup(target, arrow);
                after(1, this::runHealingLivingCases);
            });
        }
    }

    private void runHealingLivingCases() {
        runHealingLiving(PotionType.HEALING, 50.0, 54.0, false, this::runHealingLivingStrong);
    }

    private void runHealingLivingStrong() {
        runHealingLiving(PotionType.STRONG_HEALING, 50.0, 58.0, false, this::runHealingLivingSideEffects);
    }

    private void runHealingLivingSideEffects() {
        runHealingLiving(PotionType.HEALING, 50.0, 54.0, true, this::runHealingUndeadCases);
    }

    private void runHealingLiving(PotionType type, double startHealth, double expectedHealth,
                                  boolean withSideEffects, Runnable next) {
        Villager target = spawnTarget(Villager.class, startHealth);
        lastArrowDamage.remove(target.getUniqueId());
        lastPushCancelled.remove(target.getUniqueId());
        lastCombustCancelled.remove(target.getUniqueId());
        if (withSideEffects) {
            thornsProbeTargetId = target.getUniqueId();
            thornsProbeFromVictimCancelled = false;
            thornsProbeFromOtherCancelled = false;
        }
        Arrow arrow = spawnArrowAtTarget(type, playerStand, 2.0,
                withSideEffects ? 100 : 0, withSideEffects ? 2 : 0);
        after(WAIT_TICKS, () -> {
            String name = "living healing " + type + (withSideEffects ? " with side effects" : "");
            double damage = lastArrowDamage.getOrDefault(target.getUniqueId(), -1.0);
            double health = target.getHealth();
            boolean ok = damage == 0.0 && Math.abs(health - expectedHealth) < 0.5;
            String detail = "damage=" + damage + " health=" + health + " expected=" + expectedHealth;
            if (withSideEffects) {
                Boolean pushCancelled = lastPushCancelled.get(target.getUniqueId());
                Boolean combustCancelled = lastCombustCancelled.get(target.getUniqueId());
                boolean cleanupOk = !probeThorns(playerStand, target);
                ok = ok && Boolean.TRUE.equals(pushCancelled)
                        && Boolean.TRUE.equals(combustCancelled)
                        && thornsProbeFromVictimCancelled
                        && !thornsProbeFromOtherCancelled
                        && cleanupOk;
                detail += " pushCancelled=" + pushCancelled + " combustCancelled=" + combustCancelled
                        + " thornsVictimCancelled=" + thornsProbeFromVictimCancelled
                        + " thornsOtherCancelled=" + thornsProbeFromOtherCancelled
                        + " thornsAfterCleanupCancelled=" + !cleanupOk;
                thornsProbeTargetId = null;
            }
            if (ok) {
                pass(name + " (" + detail + ")");
            } else {
                fail(name, detail);
            }
            cleanup(target, arrow);
            after(1, next);
        });
    }

    private void runHealingUndeadCases() {
        runHealingUndead(PotionType.HEALING, this::runHealingUndeadStrong);
    }

    private void runHealingUndeadStrong() {
        runHealingUndead(PotionType.STRONG_HEALING, this::runHarmingCases);
    }

    private void runHealingUndead(PotionType type, Runnable next) {
        Zombie target = spawnTarget(Zombie.class, 50.0);
        lastArrowDamage.remove(target.getUniqueId());
        Arrow arrow = spawnArrowAtTarget(type, playerStand, 2.0, 0, 0);
        after(WAIT_TICKS, () -> {
            double damage = lastArrowDamage.getOrDefault(target.getUniqueId(), -1.0);
            double health = target.getHealth();
            double extraHarm = 50.0 - health - damage;
            if (damage > 0.5 && extraHarm > 0.5) {
                pass("undead healing " + type + " keeps physical+harm (damage=" + damage
                        + ", extraHarm=" + extraHarm + ")");
            } else {
                fail("undead healing " + type, "expected positive physical damage and vanilla harm; got damage="
                        + damage + " health=" + health + " extraHarm=" + extraHarm);
            }
            cleanup(target, arrow);
            after(1, next);
        });
    }

    private void runHarmingCases() {
        runHarmingLiving(PotionType.HARMING, this::runHarmingLivingStrong);
    }

    private void runHarmingLivingStrong() {
        runHarmingLiving(PotionType.STRONG_HARMING, this::runHarmingUndeadCases);
    }

    private void runHarmingLiving(PotionType type, Runnable next) {
        Villager target = spawnTarget(Villager.class, 50.0);
        lastArrowDamage.remove(target.getUniqueId());
        Arrow arrow = spawnArrowAtTarget(type, playerStand, 2.0, 0, 0);
        after(WAIT_TICKS, () -> {
            double damage = lastArrowDamage.getOrDefault(target.getUniqueId(), -1.0);
            double health = target.getHealth();
            double extraHarm = 50.0 - health - damage;
            if (damage > 0.5 && extraHarm > 0.5) {
                pass("living harming " + type + " keeps physical+harm (damage=" + damage
                        + ", extraHarm=" + extraHarm + ")");
            } else {
                fail("living harming " + type, "expected positive physical and vanilla harm; got damage="
                        + damage + " health=" + health + " extraHarm=" + extraHarm);
            }
            cleanup(target, arrow);
            after(1, next);
        });
    }

    private void runHarmingUndeadCases() {
        runHarmingUndead(PotionType.HARMING, this::runHarmingUndeadStrong);
    }

    private void runHarmingUndeadStrong() {
        runHarmingUndead(PotionType.STRONG_HARMING, this::runCrossbowCases);
    }

    private void runHarmingUndead(PotionType type, Runnable next) {
        Zombie target = spawnTarget(Zombie.class, 50.0);
        lastArrowDamage.remove(target.getUniqueId());
        Arrow arrow = spawnArrowAtTarget(type, playerStand, 2.0, 0, 0);
        after(WAIT_TICKS, () -> {
            double damage = lastArrowDamage.getOrDefault(target.getUniqueId(), -1.0);
            double health = target.getHealth();
            if (damage == 0.0 && health > 50.5) {
                pass("undead harming " + type + " zeroes physical and vanilla-heals (health="
                        + health + ")");
            } else {
                fail("undead harming " + type, "expected damage=0 and health > 50; got damage="
                        + damage + " health=" + health);
            }
            cleanup(target, arrow);
            after(1, next);
        });
    }

    private void runCrossbowCases() {
        try {
            // Player-like tagged shooter, plain arrow: +3 base damage.
            Arrow plain = spawnHeldArrow(PotionType.WATER, playerStand);
            plain.setDamage(2.0);
            plain.setWeapon(new ItemStack(Material.CROSSBOW));
            plain.setShotFromCrossbow(true);
            Bukkit.getPluginManager().callEvent(new ProjectileLaunchEvent(plain));
            check("crossbow bonus player-like", plain.getDamage() == 5.0,
                    "damage=" + plain.getDamage() + " shotFromCrossbow=" + plain.isShotFromCrossbow());

            // Untagged shooter: no bonus.
            Arrow mob = spawnHeldArrow(PotionType.WATER, mobStand);
            mob.setDamage(2.0);
            mob.setWeapon(new ItemStack(Material.CROSSBOW));
            mob.setShotFromCrossbow(true);
            Bukkit.getPluginManager().callEvent(new ProjectileLaunchEvent(mob));
            check("crossbow bonus non-player", mob.getDamage() == 2.0,
                    "damage=" + mob.getDamage());

            // Healing arrow: no bonus.
            Arrow healing = spawnHeldArrow(PotionType.HEALING, playerStand);
            healing.setDamage(2.0);
            healing.setWeapon(new ItemStack(Material.CROSSBOW));
            healing.setShotFromCrossbow(true);
            Bukkit.getPluginManager().callEvent(new ProjectileLaunchEvent(healing));
            check("crossbow bonus excluded for healing", healing.getDamage() == 2.0,
                    "damage=" + healing.getDamage());

            plain.remove();
            mob.remove();
            healing.remove();
        } catch (Throwable t) {
            fail("crossbow cases", t.toString());
        }
        after(1, this::finish);
    }

    // ---------------------------------------------------------------------
    // Event capture
    // ---------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onDamageMonitor(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow)) {
            return;
        }
        UUID id = event.getEntity().getUniqueId();
        lastArrowDamage.put(id, event.getFinalDamage());
        lastArrowDamageCancelled.put(id, event.isCancelled());
        if (thornsProbeTargetId != null && thornsProbeTargetId.equals(id)) {
            thornsProbeFromVictimCancelled = probeThorns(playerStand, event.getEntity());
            thornsProbeFromOtherCancelled = probeThorns(playerStand, mobStand);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPushMonitor(EntityPushedByEntityAttackEvent event) {
        if (event.getPushedBy() instanceof Arrow) {
            lastPushCancelled.put(event.getEntity().getUniqueId(), event.isCancelled());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onCombustMonitor(EntityCombustByEntityEvent event) {
        if (event.getCombuster() instanceof Arrow) {
            lastCombustCancelled.put(event.getEntity().getUniqueId(), event.isCancelled());
        }
    }

    private boolean probeThorns(Entity victim, Entity source) {
        DamageSource damageSource = DamageSource.builder(DamageType.THORNS)
                .withCausingEntity(source)
                .withDirectEntity(source)
                .build();
        EntityDamageEvent event = new EntityDamageEvent(victim,
                EntityDamageEvent.DamageCause.THORNS, damageSource, 1.0);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private <T extends LivingEntity> T spawnTarget(Class<T> type, double health) {
        T target = world.spawn(targetLoc, type, CreatureSpawnEvent.SpawnReason.CUSTOM, false, e -> {
            e.setAI(false);
            e.setGravity(false);
            e.setSilent(true);
            e.setPersistent(false);
            e.setInvulnerable(false);
        });
        AttributeInstance maxHealth = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(100.0);
        }
        target.setHealth(health);
        return target;
    }

    private Arrow spawnArrowAtTarget(PotionType type, LivingEntity shooter, double damage,
                                     int fireTicks, int knockback) {
        Location from = targetLoc.clone().add(-3.0, 1.0, 0.0);
        Location aim = targetLoc.clone().add(0.0, 1.0, 0.0);
        Arrow arrow = world.spawnArrow(from, aim.toVector().subtract(from.toVector()),
                1.6f, 0.0f);
        if (type != null) {
            ItemStack stack = new ItemStack(Material.TIPPED_ARROW);
            PotionMeta meta = (PotionMeta) stack.getItemMeta();
            meta.setBasePotionType(type);
            stack.setItemMeta(meta);
            arrow.setItemStack(stack);
            arrow.setBasePotionType(type);
        }
        arrow.setShooter(shooter);
        arrow.setDamage(damage);
        if (fireTicks > 0) {
            arrow.setFireTicks(fireTicks);
        }
        if (knockback > 0) {
            arrow.setKnockbackStrength(knockback);
        }
        return arrow;
    }

    private Arrow spawnHeldArrow(PotionType type, LivingEntity shooter) {
        Location from = targetLoc.clone().add(-4.0, 2.0, 0.0);
        Arrow arrow = world.spawnArrow(from, new org.bukkit.util.Vector(0, 0, 0), 0.0f, 0.0f);
        arrow.setBasePotionType(type);
        arrow.setShooter(shooter);
        return arrow;
    }

    private void cleanup(LivingEntity target, Arrow arrow) {
        if (arrow != null && arrow.isValid()) {
            arrow.remove();
        }
        if (target != null && target.isValid()) {
            target.remove();
        }
    }

    private void after(int ticks, Runnable action) {
        getServer().getScheduler().runTaskLater(this, () -> {
            if (finished) {
                return;
            }
            try {
                action.run();
            } catch (Throwable t) {
                fail("harness exception", t.toString());
                getLogger().log(java.util.logging.Level.SEVERE, "Harness step failed", t);
                finish();
            }
        }, ticks);
    }

    private void check(String name, boolean condition, String detail) {
        if (condition) {
            pass(name + " (" + detail + ")");
        } else {
            fail(name, detail);
        }
    }

    private void pass(String name) {
        passed++;
        String line = "PASS " + name;
        results.add(line);
        log(line);
    }

    private void fail(String name, String detail) {
        failed++;
        String line = "FAIL " + name + ": " + detail;
        results.add(line);
        log(line);
    }

    private void log(String message) {
        getLogger().info(message);
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        getServer().getScheduler().cancelTasks(this);
        results.add("SUMMARY passed=" + passed + " failed=" + failed);
        String output = String.join(System.lineSeparator(), results) + System.lineSeparator();
        try {
            File folder = getDataFolder();
            if (!folder.exists() && !folder.mkdirs()) {
                throw new IOException("Could not create " + folder);
            }
            Files.writeString(new File(folder, "results.txt").toPath(), output, StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Could not write results", e);
        }
        log("HARNESS_COMPLETE passed=" + passed + " failed=" + failed);
        getServer().shutdown();
    }
}
