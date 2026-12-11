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

            // Spawn enemy Purple Lancers (a different unit type from the player's
            // Blue Warrior). Each runs slightly slower than the player so it can be
            // outrun. speed = pixels/tick; attackRange = center-to-center melee
            // distance. The range is tight so a lancer only commits to a thrust once
            // it is genuinely close (fixes the "swings too early" behavior). findSpawn
            // snaps each desired spot to the nearest walkable grass tile so an enemy
            // never starts stuck inside the lake or a building.
            // findSpawn uses the enemy's display height so the walkable-tile
            // check matches the sprite's real footprint.
            int[] s1 = map.findSpawn(600, 225, ENEMY_HEIGHT, ENEMY_HEIGHT);
            // attackRange 72 scales with the bigger body (was 60 at height 96).
            Enemy e1 = new Enemy("Lancer_Idle.png", "Lancer_Run.png", "Lancer_Attack.png",
                    map, s1[0], s1[1], ENEMY_HEIGHT, 1.2, 72);
            e1.setSpeed(8);
            panel.addEnemy(e1);

            int[] s2 = map.findSpawn(500, 450, ENEMY_HEIGHT, ENEMY_HEIGHT);
            Enemy e2 = new Enemy("Lancer_Idle.png", "Lancer_Run.png", "Lancer_Attack.png",
                    map, s2[0], s2[1], ENEMY_HEIGHT, 1.0, 72);
            e2.setSpeed(8);
            panel.addEnemy(e2);

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.add(panel);
            frame.setVisible(true);
        });
    }
}
