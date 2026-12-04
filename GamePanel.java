import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * GamePanel class
 * A class that extends JPanel
 * Constructor sets background color, initializes the sprite array, installs a
 * WASD key listener, and starts an animation timer that updates player movement
 * before each repaint.
 *
 * @author Purdue CS
 * @version November 29, 2026
 */

class GamePanel extends JPanel {
    // A list that contains the sprites to be animated
    private final ArrayList<Sprite> sprites;

    // Enemy sprites that chase and attack the player
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // The single player-controlled sprite
    private AnimatedSprite player;

    // The scrolling tile-based world; null until setMap is called.
    private GameMap map;

    // Camera offset (top-left of the viewport, in world pixels). Follows the player.
    private double camX;
    private double camY;

    // Pixels moved per update tick
    private static final int PLAYER_SPEED = 2;

    // Currently held keys, for smooth multi-direction movement
    private final Set<Integer> pressedKeys = new HashSet<>();

    // True once per K-press, consumed by the update loop to start an attack.
    // Using a queued flag avoids auto-repeat when K is held down.
    private boolean attackQueued = false;

    // Toggle debug visualization of the active hitbox rectangle.
    private boolean showHitbox = true;

    public GamePanel(Color color) {
        sprites = new ArrayList<>();
        setFocusable(true);
        setBackground(color);

        // Track WASD (and arrow keys) presses for continuous movement.
        // K triggers a one-shot attack; H toggles hitbox debug overlay.
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int code = e.getKeyCode();
                // A code already present in pressedKeys is an OS auto-repeat,
                // so only react to the very first press of K / H.
                boolean firstPress = !pressedKeys.contains(code);

                if (firstPress) {
                    if (code == KeyEvent.VK_K) {
                        attackQueued = true;
                    } else if (code == KeyEvent.VK_H) {
                        showHitbox = !showHitbox;
                    }
                }
                pressedKeys.add(code);
            }

            @Override
            public void keyReleased(KeyEvent e) {
                pressedKeys.remove(e.getKeyCode());
            }
        });

        // Sets a basic timer that updates the player and calls repaint on a set interval
        new Timer(16, e -> {
            updatePlayer();
            for (Enemy en : enemies) {
                en.updateAI(player);
            }
            repaint();
        }).start();
    }

    // Designate the sprite that responds to WASD input
    public void setPlayer(AnimatedSprite p) {
        this.player = p;
        requestFocusInWindow();
    }

    // Install the scrolling world. Once set, the camera follows the player and the
    // map's collision grid constrains movement.
    public void setMap(GameMap m) {
        this.map = m;
    }

    // Method to add sprites to the game panel
    public void addSprite(Sprite s) {
        this.sprites.add(s);
    }

    // Register an enemy: it is drawn via the sprite list and updated each tick.
    public void addEnemy(Enemy e) {
        this.enemies.add(e);
        this.sprites.add(e);
    }

    /*
     * Moves the player based on held keys and toggles the run/idle animation.
     * Keeps the player inside the visible panel bounds.
     */
    private void updatePlayer() {
        if (player == null) {
            return;
        }

        // Consume a queued K-press to start a one-shot attack.
        if (attackQueued) {
            attackQueued = false;
            player.attack("attack");
        }

        // While the attack is playing, lock movement so the swing reads cleanly.
        if (player.isAttacking()) {
            player.setMoving(false);
            return;
        }

        // Build a unit-ish direction vector from the held keys.
        double dx = 0;
        double dy = 0;

        boolean left = pressedKeys.contains(KeyEvent.VK_A)
                || pressedKeys.contains(KeyEvent.VK_LEFT);
        boolean right = pressedKeys.contains(KeyEvent.VK_D)
                || pressedKeys.contains(KeyEvent.VK_RIGHT);
        boolean up = pressedKeys.contains(KeyEvent.VK_W)
                || pressedKeys.contains(KeyEvent.VK_UP);
        boolean down = pressedKeys.contains(KeyEvent.VK_S)
                || pressedKeys.contains(KeyEvent.VK_DOWN);

        if (left && !right) {
            dx = -1;
        } else if (right && !left) {
            dx = 1;
        }
        if (up && !down) {
            dy = -1;
        } else if (down && !up) {
            dy = 1;
        }

        boolean isMoving = dx != 0 || dy != 0;
        player.setMoving(isMoving);

        if (isMoving) {
            // Normalize so diagonal movement is not faster than straight movement.
            // Without this, a (1,1) vector moves ~1.41x (sqrt(2)) the intended speed.
            double length = Math.hypot(dx, dy);
            double moveX = (dx / length) * PLAYER_SPEED;
            double moveY = (dy / length) * PLAYER_SPEED;

            // Apply movement in two passes so sliding along walls still works:
            // try X first, then Y, rolling back any axis that ends in a blocked tile.
            // If the player is already standing on a blocked tile (e.g. a bad spawn),
            // allow movement so it can escape instead of being permanently frozen.
            boolean wasBlocked = playerBlocked();
            double beforeX = player.getX();
            double beforeY = player.getY();
            player.move(moveX, 0);
            if (playerBlocked() && !wasBlocked) {
                player.setPosition(beforeX, player.getY());
            }
            player.move(0, moveY);
            if (playerBlocked() && !wasBlocked) {
                player.setPosition(player.getX(), beforeY);
            }
        }

        // Keep the camera centred on the player, clamped to the world edges.
        updateCamera();
    }

    /*
     * True if the player's "feet" point (centre-bottom of the sprite) lies on a
     * blocked map tile. When there is no map installed, this never blocks so the
     * panel still works as a plain flat arena.
     */
    private boolean playerBlocked() {
        if (map == null) {
            return false;
        }
        double fx = player.getX() + player.getScaledWidth() / 2.0;
        double fy = player.getY() + player.getScaledHeight() * 0.85;
        return map.isBlocked(fx, fy);
    }

    /*
     * Moves the camera so it stays centred on the player, but never pans past the
     * world boundary. If the world is smaller than the viewport it is centred.
     */
    private void updateCamera() {
        if (map == null || player == null) {
            return;
        }
        int vpW = getWidth() > 0 ? getWidth() : 800;
        int vpH = getHeight() > 0 ? getHeight() : 600;
        int worldW = map.getWorldWidth();
        int worldH = map.getWorldHeight();

        double focusX = player.getX() + player.getScaledWidth() / 2.0;
        double focusY = player.getY() + player.getScaledHeight() / 2.0;

        double targetX = focusX - vpW / 2.0;
        double targetY = focusY - vpH / 2.0;

        if (worldW <= vpW) {
            targetX = (worldW - vpW) / 2.0;
        } else {
            targetX = Math.max(0, Math.min(worldW - vpW, targetX));
        }
        if (worldH <= vpH) {
            targetY = (worldH - vpH) / 2.0;
        } else {
            targetY = Math.max(0, Math.min(worldH - vpH, targetY));
        }
        camX = targetX;
        camY = targetY;
    }

    /*
     * Fallback used when no map is installed: keep the player inside the viewport.
     */
    private void clampToBounds() {
        if (map != null) {
            return;
        }
        int boundsW = getWidth() > 0 ? getWidth() : 800;
        int boundsH = getHeight() > 0 ? getHeight() : 600;

        double newX = player.getX();
        double newY = player.getY();

        if (newX < 0) {
            newX = 0;
        }
        if (newY < 0) {
            newY = 0;
        }
        if (newX + player.getScaledWidth() > boundsW) {
            newX = boundsW - player.getScaledWidth();
        }
        if (newY + player.getScaledHeight() > boundsH) {
            newY = boundsH - player.getScaledHeight();
        }

        player.setPosition(newX, newY);
    }

    // Method that loops through all sprites and draws them every time repaint is called by the timer
    protected void paintComponent(Graphics g) {
        // This super call is required!
        super.paintComponent(g);

        // Work in screen space for the background clear, then switch to a camera-
        // translated context so all world content (map + sprites) pans together.
        Graphics2D world = (Graphics2D) g.create();
        world.translate((int) -camX, (int) -camY);

        // Paint the terrain/decor first (it sits behind the characters).
        if (map != null) {
            map.draw(world);
        }

        // Loop through sprites and call draw on each (in world coordinates).
        for (Sprite s : sprites) {
            s.draw(world, s.getX(), s.getY(), getWidth(), getHeight());
        }

        // Debug overlay: draw the active attack hitbox for the current frame.
        if (showHitbox && player != null && player.isAttacking()) {
            Rectangle hb = player.getCurrentHitbox();
            if (hb != null) {
                // Translucent red fill to show the damage region
                world.setColor(new Color(255, 0, 0, 70));
                world.fill(hb);
                // Solid red border
                world.setColor(Color.RED);
                world.setStroke(new BasicStroke(2f));
                world.draw(hb);
            }
        }

        world.dispose();
    }

}
