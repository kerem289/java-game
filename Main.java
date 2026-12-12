import javax.swing.*;
import java.awt.*;

/**
 * Main class
 * Creates the SwingUtilities invoke later
 * Initializes the GamePanel object and adds sprites
 *
 * @author Purdue CS
 * @version April 10, 2026
 */

public class Main {

    // Main method for the program
    public static void main(String[] args) {
        // Run the GUI
        createGUI();
    }

    /*
     * Declares the invokeLater()
     * Sets up the JFrame and GamePanel
     * Adds sprites to the GamePanel
     */
    private static void createGUI() {
        SwingUtilities.invokeLater(() -> {
            // Initialize JFrame
            JFrame frame = new JFrame("The Courageous Shall Survive");

            // Initialize GamePanel to be a dark green
            GamePanel panel = new GamePanel(Color.decode("#2f7a30"));

            // Build a tile-based world slightly larger than the 800x600 viewport so
            // the camera scrolls as the player moves. 20x15 tiles = 960x720 px. The map
            // draws its own terrain, so the panel background color only shows in the
            // (empty) margins.
            GameMap map = new GameMap(20, 15);
            panel.setMap(map);

            // Display height for the player (source frames are 192px tall).
            // 96 keeps the sprites crisp while rendering them slightly smaller.
            final int CHAR_HEIGHT = 96;

            // Display height for enemies, rendered a bit larger than the player
            // so they feel threatening on screen. 112 is ~17 % bigger than 96.
            // All collision / hitbox code (getBodyRectangle, isBodyBlocked,
            // getAttackReachBox base box, updateAI centres) derives its size
            // from the sprite's scaled dimensions, so bumping this one number
            // automatically grows the enemy's walkable footprint, arrow target,
            // melee target, and the base of its attack reach box.
            final int ENEMY_HEIGHT = 112;

            // Create the single player-controlled Tiny Swords warrior near the
            // top-left "base" area, on open grass clear of the buildings. findSpawn
            // guarantees the requested spot is walkable (and nudges it if not).
            int[] spawn = map.findSpawn(120, 240, CHAR_HEIGHT, CHAR_HEIGHT);
            AnimatedSprite player = new AnimatedSprite(
                    "Warrior_Idle.png", "idle", spawn[0], spawn[1], CHAR_HEIGHT);
            player.addAnimation("run", "Warrior_Run.png", CHAR_HEIGHT);
            player.addAnimation("attack", "Warrior_Attack1.png", CHAR_HEIGHT);
            // Play "run" while moving, "idle" when standing still
            player.setStateAnimations("idle", "run");
            // Slow the animation: advance one frame every 6 ticks (~10 fps at 60 Hz)
            player.setSpeed(6);

            // Attack is a one-shot: it plays once and does NOT loop.
            player.setNonLooping("attack");

            // Record the per-frame sword hitboxes for the attack animation.
            // Coordinates are in the source frame's pixel space (192x192).
            // Frames 0-1 are the windup (no hitbox); frames 2-3 are the active swing.
            // The hitbox lives on the sword side (right of the sprite when facing right).
            player.addHitbox("attack", 2, 96, 60, 90, 80);
            player.addHitbox("attack", 3, 104, 72, 80, 64);

            // Register the player (drives WASD movement) and add it for drawing
            panel.setPlayer(player);
            panel.addSprite(player);

            // Alternate character: a Blue Archer. Shares the same spawn point and
            // is toggled in/out with Q. Its attack is a ranged shot (Archer_Shoot),
            // so its hitbox sits further out in front of the body than the warrior's.
            AnimatedSprite archer = new AnimatedSprite(
                    "Archer_Idle.png", "idle", spawn[0], spawn[1], CHAR_HEIGHT);
            archer.addAnimation("run", "Archer_Run.png", CHAR_HEIGHT);
            archer.addAnimation("attack", "Archer_Shoot.png", CHAR_HEIGHT);
            archer.setStateAnimations("idle", "run");
            archer.setSpeed(6);
            archer.setNonLooping("attack");
            // Ranged: pressing K plays the shot animation and fires a real Arrow
            // projectile that travels in front of the archer and expires after a
            // fixed distance (see Arrow). No per-frame body hitboxes are needed.
            archer.setRanged(true);
            panel.setAltPlayer(archer);

            // Level waves of three enemy types: Purple Lancers, Black Archers,
            // and Red Warriors (all different unit types from the player's Blue
            // Warrior). The panel hands us the wave number so each cleared level
            // can be made measurably harder:
            //   - Lancers run 1.2 px/tick, reaching 1.6 by level 6.
            //   - Black Archers are ranged kiting enemies: they hold their
            //     distance and loose arrows; they appear from level 3 on as a
            //     single slot per wave.
            //   - Red Warriors are fastest (2.0, up to 2.4) with the shortest
            //     wind-up, so they punish hesitation; they appear from level 2
            //     on and make up a growing share of each wave.
            // attackRange 72 scales with the bigger body (was 60 at height 96).
            // findSpawn (called by the panel) snaps each desired spot to the nearest
            // walkable grass tile so an enemy never starts stuck in the lake or a
            // building, using the enemy's display height for the footprint check.
            panel.setEnemyFactory((x, y, type, lvl) -> {
                if ("archer".equals(type)) {
                    // Black Archer: the ranged kiting enemy. It keeps the player
                    // at bow distance and shoots at it. Speed climbs 1.3 -> 1.6
                    // per level so kiting it around walls gets expensive; the
                    // big "attack range" (168) is really its preferred shooting
                    // band, not a melee reach.
                    double aSpeed = Math.min(1.6, 1.3 + (lvl - 1) * 0.06);
                    Enemy e = new Enemy("BlackArcher_Idle.png", "BlackArcher_Run.png",
                            "BlackArcher_Shoot.png",
                            map, x, y, ENEMY_HEIGHT, aSpeed, 168);
                    e.setSpeed(8);
                    e.setRanged(true);
                    // Ranged: a committed "swing" releases an arrow on its 3rd
                    // frame (matching the player archer's let-go timing) and
                    // never deals contact damage.
                    e.setAttackWindup(24);
                    e.setLockOnTicks(8);
                    e.setAttackCooldown(40);
                    // Prefer to hold ~150 px of distance, close in from up to
                    // 220, and back away once the player is within 90.
                    e.setRangedBand(150, 220, 90);
                    return e;
                }
                if ("warrior".equals(type)) {
                    // Red Warrior: the fast, aggressive type. Shorter wind-up
                    // (6 ticks) than the lancer's 12, so it punishes hesitation.
                    // Gains +0.08 px/tick per level (1.88 at level 2, 2.04 at
                    // level 4, capped at 2.2) - by the final wave it exceeds the
                    // player's speed, so kiting gets expensive.
                    double wSpeed = Math.min(2.2, 1.8 + (lvl - 1) * 0.08);
                    Enemy e = new Enemy("RedWarrior_Idle.png", "RedWarrior_Run.png",
                            "RedWarrior_Attack1.png",
                            map, x, y, ENEMY_HEIGHT, wSpeed, 64);
                    e.setSpeed(8);
                    e.setAttackWindup(6);
                    e.setLockOnTicks(4);
                    e.setAttackCooldown(14);
                    return e;
                }
                // Purple Lancer: the baseline chaser, gaining +0.06 px/tick per
                // level (1.2 at level 1, capped at 1.8 so the player can always
                // outrun them and kite a wave of lancers).
                double lSpeed = Math.min(1.8, 1.2 + (lvl - 1) * 0.06);
                Enemy e = new Enemy("Lancer_Idle.png", "Lancer_Run.png", "Lancer_Attack.png",
                        map, x, y, ENEMY_HEIGHT, lSpeed, 72);
                e.setSpeed(8);
                return e;
            }, ENEMY_HEIGHT);

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.add(panel);
            frame.setVisible(true);
        });
    }
}
