import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Arrow class
 * A small ranged projectile fired by the archer. It travels horizontally in the
 * direction it was shot at a fixed speed and disappears once its lifetime
 * (i.e. its total travel distance) is exhausted, or when it strikes an enemy.
 *
 * The arrow artwork (a 64x64 image) is loaded once, pre-scaled, and pre-flipped
 * so each frame is a cheap 1:1 blit — same technique the sprites use.
 *
 * @author Purdue CS
 * @version December 11, 2026
 */
class Arrow {

    // Path to the single-frame arrow image from the asset pack.
    private static final String ARROW_IMAGE =
            "Tiny Swords (Free Pack)/Units/Black Units/Archer/Arrow.png";

    // 64px source scaled down to ~16px so it reads as a small projectile next
    // to the 96px-tall characters.
    private static final double SCALE = 0.25;

    // Pixels the arrow moves per update tick (60 ticks/sec -> 600 px/s).
    private static final double SPEED = 10;

    // Ticks the arrow stays on screen before vanishing (~1 second, ~600 px).
    private static final int LIFETIME = 60;

    // Lazily loaded, shared by every arrow instance (right-facing + mirrored).
    private static BufferedImage cachedNormal;
    private static BufferedImage cachedFlipped;

    // Horizontal position; vertical position is fixed (arrows fly straight).
    private double x;
    private final double y;
    // 1 = flying right, -1 = flying left.
    private final int direction;
    // Remaining lifetime; hits zero when the arrow has traveled its full distance.
    private int ticksLeft = LIFETIME;
    // False once the arrow expires or hits something; the panel removes it.
    private boolean alive = true;
    // True when this arrow belongs to an enemy archer and can damage the
    // player; player arrows (the default) damage enemies instead.
    private final boolean hostile;

    /**
     * Creates a player arrow at the given world position, flying in the
     * given direction.
     *
     * @param x         World-space x (left edge of the arrow) where it spawns.
     * @param y         World-space y (top edge of the arrow) where it spawns.
     * @param direction 1 for right, -1 for left.
     */
    public Arrow(double x, double y, int direction) {
        this(x, y, direction, false);
    }

    /**
     * Creates an arrow at the given world position, flying in the given
     * direction, optionally as an enemy projectile.
     *
     * @param x         World-space x (left edge of the arrow) where it spawns.
     * @param y         World-space y (top edge of the arrow) where it spawns.
     * @param direction 1 for right, -1 for left.
     * @param hostile   True if the arrow damages the player instead of enemies.
     */
    public Arrow(double x, double y, int direction, boolean hostile) {
        this.x = x;
        this.y = y;
        this.direction = (direction < 0) ? -1 : 1;
        this.hostile = hostile;
        loadImages();
    }

    /**
     * @return True if this arrow was fired by an enemy and can hurt the player.
     */
    public boolean isHostile() {
        return hostile;
    }

    /**
     * Load and pre-scale the arrow image (and its mirrored copy) exactly once.
     */
    private static void loadImages() {
        if (cachedNormal != null) {
            return;
        }
        BufferedImage src = null;
        try {
            src = ImageIO.read(new File(ARROW_IMAGE));
        } catch (IOException e) {
            e.printStackTrace();
        }

        int srcW = (src != null) ? src.getWidth() : 16;
        int srcH = (src != null) ? src.getHeight() : 16;
        int w = Math.max(1, (int) (srcW * SCALE));
        int h = Math.max(1, (int) (srcH * SCALE));

        cachedNormal = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = cachedNormal.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (src != null) {
            g.drawImage(src, 0, 0, w, h, null);
        } else {
            // Fallback: a plain shaft if the asset is missing, so the shot is
            // still visible even in a degraded state.
            g.setColor(new Color(120, 90, 50));
            g.fillRect(0, h / 2 - 1, w, 3);
        }
        g.dispose();

        cachedFlipped = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D mg = cachedFlipped.createGraphics();
        mg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        mg.translate(w, 0);
        mg.scale(-1, 1);
        mg.drawImage(cachedNormal, 0, 0, null);
        mg.dispose();
    }

    /**
     * Advance the arrow one tick: move it and count down its lifetime.
     * The arrow disappears automatically once its travel distance is used up.
     */
    public void update() {
        if (!alive) {
            return;
        }
        x += direction * SPEED;
        ticksLeft--;
        if (ticksLeft <= 0) {
            alive = false;
        }
    }

    /**
     * Remove the arrow from play (e.g. after it hits an enemy).
     */
    public void kill() {
        alive = false;
    }

    /**
     * @return True while the arrow is still on screen.
     */
    public boolean isAlive() {
        return alive;
    }

    /**
     * @return The arrow's current body rectangle in world coordinates.
     */
    public Rectangle getBounds() {
        int size = imageWidth();
        return new Rectangle((int) x, (int) y, size, size);
    }

    /**
     * @return The rendered width of the arrow image in pixels.
     */
    private int imageWidth() {
        return (cachedNormal != null) ? cachedNormal.getWidth() : 16;
    }

    /**
     * Blit the arrow at its current world position.
     *
     * @param g The world-space graphics context to draw into.
     */
    public void draw(Graphics2D g) {
        if (!alive) {
            return;
        }
        BufferedImage img = (direction == -1) ? cachedFlipped : cachedNormal;
        g.drawImage(img, (int) x, (int) y, null);
    }
}
