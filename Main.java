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
            JFrame frame = new JFrame("Sprite Example");

            // Initialize GamePanel to be a dark green
            GamePanel panel = new GamePanel(Color.decode("#2f7a30"));

            // Display height for all characters (source frames are 192px tall).
            // 96 keeps the sprites crisp while rendering them slightly smaller.
            final int CHAR_HEIGHT = 96;

            // Create the single player-controlled Tiny Swords warrior.
            // Uses the Blue Warrior sprite sheets (idle + run + attack).
            AnimatedSprite player = new AnimatedSprite(
                    "Warrior_Idle.png", "idle", 200, 300, CHAR_HEIGHT);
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

            // Spawn enemy Purple Lancers (a different unit type from the player's
            // Blue Warrior). Each runs slightly slower than the player so it can be
            // outrun. speed = pixels/tick; attackRange = center-to-center melee
            // distance. The range is tight so a lancer only commits to a thrust once
            // it is genuinely close (fixes the "swings too early" behavior).
            Enemy e1 = new Enemy("Lancer_Idle.png", "Lancer_Run.png", "Lancer_Attack.png",
                    600, 150, CHAR_HEIGHT, 1.2, 60);
            e1.setSpeed(8);
            panel.addEnemy(e1);

            Enemy e2 = new Enemy("Lancer_Idle.png", "Lancer_Run.png", "Lancer_Attack.png",
                    650, 450, CHAR_HEIGHT, 1.0, 60);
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
