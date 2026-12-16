package io.github.henfredemars.arrowsplus;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/**
 * Identifies arrows that should be treated as player-shot.
 *
 * <p>In normal builds this is exactly {@link Player}. A test-only build also accepts
 * entities carrying {@link #TEST_PLAYER_TAG}, so the integration harness can exercise
 * the player paths on a real server without a client joining. The test build is
 * selected at compile time (see build.gradle.kts); the released jar always has
 * {@code BuildFlags.TEST_BUILD == false}, so the tag has no effect in production.
 */
final class PlayerShots {

    static final String TEST_PLAYER_TAG = "arrowsplus:test-player";

    private PlayerShots() {}

    static boolean isPlayerShot(Entity entity) {
        return entity instanceof Player
                || (BuildFlags.TEST_BUILD && entity.getScoreboardTags().contains(TEST_PLAYER_TAG));
    }
}
