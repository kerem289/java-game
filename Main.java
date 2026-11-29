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

            // Create the single player-controlled Tiny Swords warrior.
            // Uses the Blue Warrior sprite sheets (idle + run) from the
            // Tiny Swords (Free Pack).
            String warriorBase = "Tiny Swords (Free Pack)/Units/Blue Units/Warrior/";

            AnimatedSprite player = new AnimatedSprite(
                    warriorBase + "Warrior_Idle.png", "idle", 200, 300, 64);
            player.addAnimation("run", warriorBase + "Warrior_Run.png", 64);
            // Play "run" while moving, "idle" when standing still
            player.setStateAnimations("idle", "run");
            // Slow the animation: advance one frame every 6 ticks (~10 fps at 60 Hz)
            player.setSpeed(6);

            // Register the player (drives WASD movement) and add it for drawing
            panel.setPlayer(player);
            panel.addSprite(player);

            // Set up the frame parameters and make visible
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.add(panel);
            frame.setVisible(true);
        });
    }
}
