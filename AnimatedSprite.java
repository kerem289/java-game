import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AnimatedSprite class
 * Loads one or more horizontal sprite sheets (strips of square frames) as named
 * animations, slices them into frames, and plays the current animation. The sprite
 * manages its own position, scale, facing direction and "moving" state so it can be
 * driven by external input (for example, a player controller).
 *
 * @author Purdue CS
 * @version November 29, 2026
 */
class AnimatedSprite implements Sprite {

    // Named animation sets, each is an array of frames
    private final Map<String, BufferedImage[]> animations = new LinkedHashMap<>();
    // Name of the currently playing animation
    private String currentAnimation;
    // Index of the frame being displayed
    private int currentFrame = 0;
    // x y coordinate
    private double x;
    private double y;
    // Scale factor for rendering
    private double scale;
    // Animation speed - frames tick every N updates
    private int speed = 1;
    // Counter to track timing between frame advances
    private int frameTick = 0;
    // Direction: 1 = facing right (default), -1 = facing left (flipped)
    private int direction = 1;
    // Whether the sprite is currently in a "moving" state (used to pick run vs idle)
    private boolean moving = false;
    // The animation name to play while moving
    private String runAnimation;
    // The animation name to play while idle
    private String idleAnimation;

    /**
     * Primary constructor.
     *
     * @param spriteSheetPath Path to the first horizontal sprite sheet image file.
     * @param animName        Name to assign to the first animation.
     * @param x               Starting x position.
     * @param y               Starting y position.
     * @param displayHeight   Desired height to render the sprite (width scales proportionally).
     */
    public AnimatedSprite(String spriteSheetPath, String animName, int x, int y, int displayHeight) {
        this.x = x;
        this.y = y;
        addAnimation(animName, spriteSheetPath, displayHeight);
        this.currentAnimation = animName;
    }

    /**
     * Load an additional sprite sheet as a named animation.
     *
     * @param name            The key for this animation.
     * @param spriteSheetPath Path to the horizontal sprite sheet image file.
     * @param displayHeight   Desired render height (sets scale).
     */
    public void addAnimation(String name, String spriteSheetPath, int displayHeight) {
        BufferedImage sheet = null;
        try {
            sheet = ImageIO.read(new File(spriteSheetPath));
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (sheet == null) {
            animations.put(name, new BufferedImage[]{
                    new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB)});
            return;
        }

        // Tiny Swords frames are square: frame width equals the sheet height.
        int frameWidth = sheet.getHeight();
        int numFrames = Math.max(1, sheet.getWidth() / frameWidth);

        BufferedImage[] frames = new BufferedImage[numFrames];
        for (int i = 0; i < numFrames; i++) {
            frames[i] = sheet.getSubimage(i * frameWidth, 0, frameWidth, sheet.getHeight());
        }
        animations.put(name, frames);

        // Scale relative to the current animation's natural height
        double scaleRatio = (double) displayHeight / sheet.getHeight();
        this.scale = scaleRatio;
    }

    /**
     * Configure the run/idle animation names used for state-based switching.
     *
     * @param idle Name of the animation to play when not moving.
     * @param run  Name of the animation to play when moving.
     */
    public void setStateAnimations(String idle, String run) {
        this.idleAnimation = idle;
        this.runAnimation = run;
        this.currentAnimation = idle;
    }

    /**
     * Update the moving state. If matching state animations exist, the sprite
     * automatically switches between run and idle.
     *
     * @param moving True if the sprite is currently moving.
     */
    public void setMoving(boolean moving) {
        this.moving = moving;
        if (moving && runAnimation != null && animations.containsKey(runAnimation)) {
            setAnimation(runAnimation);
        } else if (!moving && idleAnimation != null && animations.containsKey(idleAnimation)) {
            setAnimation(idleAnimation);
        }
    }

    /**
     * Switch the currently playing animation by name.
     *
     * @param name The animation key to play.
     */
    public void setAnimation(String name) {
        if (animations.containsKey(name) && !name.equals(currentAnimation)) {
            currentAnimation = name;
            currentFrame = 0;
            frameTick = 0;
        }
    }

    /**
     * Translate the sprite by the given delta and set facing based on horizontal motion.
     *
     * @param dx Horizontal movement this step.
     * @param dy Vertical movement this step.
     */
    public void move(double dx, double dy) {
        this.x += dx;
        this.y += dy;
        if (dx < 0) {
            setDirection(-1);
        } else if (dx > 0) {
            setDirection(1);
        }
    }

    /**
     * Directly set the position.
     *
     * @param x New x position.
     * @param y New y position.
     */
    public void setPosition(double x, double y) {
        this.x = x;
        this.y = y;
    }

    @Override
    public void draw(Graphics2D g, double xx, double yy, int frameW, int frameH) {
        // The sprite manages its own position, so xx/yy from the interface are ignored.
        BufferedImage[] frames = animations.get(currentAnimation);
        if (frames == null || frames.length == 0) {
            return;
        }

        // Advance animation frame
        frameTick++;
        if (frameTick >= speed) {
            currentFrame = (currentFrame + 1) % frames.length;
            frameTick = 0;
        }

        // Get current frame image
        BufferedImage frameImg = frames[currentFrame];
        int drawW = (int) (frameImg.getWidth() * scale);
        int drawH = (int) (frameImg.getHeight() * scale);

        Graphics2D g2d = (Graphics2D) g.create();
        // Crisp pixel-art scaling (no blur)
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        if (direction == -1) {
            g2d.translate((int) this.x + drawW, (int) this.y);
            g2d.scale(-1, 1);
            g2d.drawImage(frameImg, 0, 0, drawW, drawH, null);
        } else {
            g2d.drawImage(frameImg, (int) this.x, (int) this.y, drawW, drawH, null);
        }

        g2d.dispose();
    }

    @Override
    public double getX() {
        return this.x;
    }

    @Override
    public double getY() {
        return this.y;
    }

    /**
     * Get the scaled width of the sprite.
     *
     * @return The width in pixels after scaling.
     */
    public int getScaledWidth() {
        BufferedImage[] frames = animations.get(currentAnimation);
        if (frames == null || frames.length == 0) {
            return 0;
        }
        return (int) (frames[0].getWidth() * scale);
    }

    /**
     * Get the scaled height of the sprite.
     *
     * @return The height in pixels after scaling.
     */
    public int getScaledHeight() {
        BufferedImage[] frames = animations.get(currentAnimation);
        if (frames == null || frames.length == 0) {
            return 0;
        }
        return (int) (frames[0].getHeight() * scale);
    }

    /**
     * Set the animation speed (lower = faster).
     *
     * @param speed Number of draws between frame advances.
     */
    public void setSpeed(int speed) {
        this.speed = Math.max(1, speed);
    }

    /**
     * Set the direction the sprite faces.
     *
     * @param dir 1 for right, -1 for left.
     */
    public void setDirection(int dir) {
        this.direction = (dir < 0) ? -1 : 1;
    }

    /**
     * @return The current facing direction (1 right, -1 left).
     */
    public int getDirection() {
        return this.direction;
    }
}
