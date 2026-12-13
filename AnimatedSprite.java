import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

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

    // Named animation sets, each is an array of pre-scaled frames ready for blitting
    private final Map<String, BufferedImage[]> animations = new LinkedHashMap<>();
    // Mirror of the above, pre-flipped horizontally, so facing-left is a cheap 1:1 blit
    private final Map<String, BufferedImage[]> flippedAnimations = new LinkedHashMap<>();
    // Which animation keys should NOT loop (e.g. one-shot attacks)
    private final Set<String> nonLooping = new HashSet<>();
    // Cache of per-frame opaque-body bounds in the coordinates of the actual
    // (pre-scaled / pre-flipped) image that gets blitted. Keyed by a string
    // of animation name + frame index + facing, so combat can use a tight
    // body rectangle instead of the whole padded sprite frame.
    private final Map<String, int[]> bodyBounds = new LinkedHashMap<>();
    // True while a one-shot attack is playing
    private boolean attacking = false;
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
    // True for archer-type characters whose attack spawns a flying projectile
    // instead of using a body-attached per-frame hitbox.
    private boolean ranged = false;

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
            BufferedImage[] blank = new BufferedImage[]{
                    new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB)};
            animations.put(name, blank);
            flippedAnimations.put(name, blank.clone());
            return;
        }

        // Tiny Swords frames are square: frame width equals the sheet height.
        int srcFrameWidth = sheet.getHeight();
        int srcFrameHeight = sheet.getHeight();
        int numFrames = Math.max(1, sheet.getWidth() / srcFrameWidth);

        // Pre-scale each frame once at load time to avoid expensive per-frame scaling during rendering.
        double scaleRatio = (double) displayHeight / srcFrameHeight;
        int scaledW = Math.max(1, (int) (srcFrameWidth * scaleRatio));
        int scaledH = Math.max(1, (int) (srcFrameHeight * scaleRatio));

        BufferedImage[] frames = new BufferedImage[numFrames];
        for (int i = 0; i < numFrames; i++) {
            BufferedImage srcFrame = sheet.getSubimage(i * srcFrameWidth, 0, srcFrameWidth, srcFrameHeight);
            BufferedImage scaledFrame = new BufferedImage(scaledW, scaledH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2d = scaledFrame.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2d.drawImage(srcFrame, 0, 0, scaledW, scaledH, null);
            g2d.dispose();
            frames[i] = scaledFrame;
        }
        animations.put(name, frames);

        // Pre-flip each frame horizontally (mirror) so left-facing movement is a
        // plain 1:1 blit at draw time, removing the per-frame translate+scale transform.
        BufferedImage[] flipped = new BufferedImage[numFrames];
        for (int i = 0; i < numFrames; i++) {
            BufferedImage mirrored = new BufferedImage(scaledW, scaledH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D mg = mirrored.createGraphics();
            mg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            mg.translate(scaledW, 0);
            mg.scale(-1, 1);
            mg.drawImage(frames[i], 0, 0, null);
            mg.dispose();
            flipped[i] = mirrored;
        }
        flippedAnimations.put(name, flipped);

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
        // Do not interrupt an ongoing attack animation with run/idle switching.
        if (attacking) {
            return;
        }
        if (moving && runAnimation != null && animations.containsKey(runAnimation)) {
            setAnimation(runAnimation);
        } else if (!moving && idleAnimation != null && animations.containsKey(idleAnimation)) {
            setAnimation(idleAnimation);
        }
    }

    /**
     * Mark an animation as one-shot (it plays once and stops instead of looping).
     *
     * @param animName The animation key to make non-looping.
     */
    public void setNonLooping(String animName) {
        nonLooping.add(animName);
    }

    /**
     * Reset the sprite's animation/combat state to its initial idle condition. Clears
     * any in-progress one-shot attack, returns to the idle animation (or the first
     * registered animation), and resets the frame counters. Position is untouched;
     * callers that need a positional reset set that separately. Used when the game
     * restarts so the player does not stay locked mid-swing.
     */
    public void resetAnimationState() {
        attacking = false;
        moving = false;
        currentFrame = 0;
        frameTick = 0;
        // Prefer the idle state animation if configured, else the first animation.
        if (idleAnimation != null && animations.containsKey(idleAnimation)) {
            currentAnimation = idleAnimation;
        } else if (!animations.isEmpty()) {
            currentAnimation = animations.keySet().iterator().next();
        }
    }

    /**
     * Start a one-shot attack animation if the sprite is not already attacking.
     *
     * @param animName The attack animation to play.
     * @return True if the attack started, false if already attacking or unknown anim.
     */
    public boolean attack(String animName) {
        if (attacking || !animations.containsKey(animName)) {
            return false;
        }
        attacking = true;
        currentAnimation = animName;
        currentFrame = 0;
        frameTick = 0;
        return true;
    }

    /**
     * @return True while a one-shot attack animation is playing.
     */
    public boolean isAttacking() {
        return attacking;
    }

    /**
     * @return The index of the frame currently being displayed.
     */
    public int getCurrentFrame() {
        return currentFrame;
    }

    /**
     * Mark this character as ranged (its "attack" animation spawns a projectile).
     *
     * @param ranged True if the character shoots projectiles when attacking.
     */
    public void setRanged(boolean ranged) {
        this.ranged = ranged;
    }

    /**
     * @return True if this character fires projectiles when attacking.
     */
    public boolean isRanged() {
        return ranged;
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
            frameTick = 0;
            if (currentFrame + 1 < frames.length) {
                currentFrame++;
            } else if (nonLooping.contains(currentAnimation)) {
                // One-shot animation finished: end attack and resume idle/run.
                attacking = false;
                setMoving(this.moving);
                // Refresh frames reference after switching animation.
                frames = animations.get(currentAnimation);
                if (frames == null || frames.length == 0) {
                    return;
                }
            } else {
                currentFrame = 0;
            }
        }

        // Frames are pre-scaled AND pre-flipped at load time, so both facing
        // directions are a single 1:1 integer blit. No per-frame transform or
        // interpolation hint is needed, which removes the lag while moving.
        BufferedImage frameImg;
        if (direction == -1) {
            BufferedImage[] flipFrames = flippedAnimations.get(currentAnimation);
            frameImg = (flipFrames != null && currentFrame < flipFrames.length)
                    ? flipFrames[currentFrame] : frames[currentFrame];
        } else {
            frameImg = frames[currentFrame];
        }

        g.drawImage(frameImg, (int) this.x, (int) this.y, null);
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
        // Frames are pre-scaled, so their actual width is the display width.
        return frames[0].getWidth();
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
        // Frames are pre-scaled, so their actual height is the display height.
        return frames[0].getHeight();
    }

    /**
     * Compute the tight world-space body rectangle of the character currently
     * displayed: the bounding box of all opaque (non-transparent) pixels of the
     * active frame, translated to the sprite's world position. Sprite sheets pad
     * the artwork inside a large square frame (e.g. empty ground below the feet),
     * so the full frame is NOT a fair hitbox - using it lets attacks connect
     * "through" empty space above or below the visible body.
     *
     * The result is cached per animation/frame/facing, so the pixel scan happens
     * exactly once and every later combat check is a cheap array lookup.
     *
     * @return The opaque-body Rectangle in world coordinates, or null if no
     *         animation is loaded.
     */
    public Rectangle getBodyRectangle() {
        BufferedImage[] frames = animations.get(currentAnimation);
        if (frames == null || currentFrame >= frames.length) {
            return null;
        }
        BufferedImage[] flipFrames = flippedAnimations.get(currentAnimation);
        BufferedImage img = (direction == -1 && flipFrames != null
                && currentFrame < flipFrames.length)
                ? flipFrames[currentFrame] : frames[currentFrame];

        // Cache key distinguishes normal vs. mirrored frames, whose opaque
        // bounds differ in x (but not in size).
        String key = currentAnimation + "#" + currentFrame
                + (direction == -1 ? "#f" : "#n");
        int[] bb = bodyBounds.get(key);
        if (bb == null) {
            bb = computeOpaqueBounds(img);
            bodyBounds.put(key, bb);
        }
        return new Rectangle((int) x + bb[0], (int) y + bb[1], bb[2], bb[3]);
    }

    // Cached per-sprite collision insets, see getCollisionInsets().
    private double[] collisionInsets;

    /**
     * Compute this sprite's collision-box insets from its OWN art, as fractions
     * of the frame size: {left, top, right, bottom}.
     *
     * <p>Every character in the game uses a different sprite sheet (the player's
     * warrior, the lancer, the red warrior, the black archer...), and their
     * visible bodies sit at different offsets inside the padded frame. A single
     * global inset set therefore fits one character and misaligns the others
     * (e.g. the lancer's head starts ~15% down the frame, its body ends ~62%
     * down, while the warrior's are ~25% and ~71%). Measuring each sprite's
     * opaque pixels the same way {@link #getBodyRectangle()} does guarantees the
     * collision box hugs the visible body for every character, so walls stop
     * each of them at the same visible distance from all four directions.
     *
     * <p>The scan unions all frames of the "idle" animation with those of the
     * "run" animation (if one is configured). Attack frames are deliberately
     * excluded: their outstretched arms would inflate the box. Including the
     * run frames matters because characters walk around in that pose, and some
     * sheets (e.g. the lancer) shift their body several pixels left/right or
     * lift a foot between run frames; a box measured from idle alone lets the
     * visible body poke outside it mid-stride, so the character visibly clips
     * into walls and rocks while moving. The union keeps the box constant
     * across the walk cycle while still containing the body in every frame.
     * The result is cached, so the pixel scan happens exactly once per sprite.
     *
     * @return A double[4] of {left, top, right, bottom} fractions in [0, 0.5].
     */
    public double[] getCollisionInsets() {
        if (collisionInsets != null) {
            return collisionInsets;
        }
        BufferedImage[] frames = animations.get("idle");
        if (frames == null || frames.length == 0) {
            // No "idle" set (unusual): fall back to the first loaded animation.
            frames = animations.values().iterator().next();
        }
        // Also union the run cycle: it is the pose actually walked around in,
        // and its feet/body shift must stay inside the box (see javadoc).
        BufferedImage[] runFrames = animations.get(runAnimation);
        // Shared union accumulator {left, top, right, bottom}; both scan loops
        // fold into it via unionFrameBounds.
        double[] acc = new double[]{1, 1, 0, 0};
        boolean found = unionFrameBounds(frames, acc)
                | unionFrameBounds(runFrames, acc);
        double l = acc[0], t = acc[1], r = acc[2], b = acc[3];
        if (!found) {
            // Degenerate frame: keep a modest default box rather than the full
            // padded frame, so a blank sprite doesn't become a giant wall.
            l = 0.20;
            t = 0.15;
            r = 0.30;
            b = 0.30;
        }
        collisionInsets = new double[]{l, t, r, b};
        return collisionInsets;
    }

    /**
     * Folds the opaque bounds of every frame in the given animation into the
     * running inset union {@code acc} = {left, top, right, bottom}. Returns
     * true if any usable frame was found. All frames of one animation share
     * the sheet's square geometry, so the first frame's size is the denominator
     * for every fraction in that animation.
     */
    private boolean unionFrameBounds(BufferedImage[] frames, double[] acc) {
        boolean found = false;
        if (frames == null || frames.length == 0) {
            return false;
        }
        int fw = frames[0].getWidth();
        int fh = frames[0].getHeight();
        for (BufferedImage img : frames) {
            int[] bb = computeOpaqueBounds(img); // {minX, minY, w, h}
            if (bb[2] <= 0 || bb[3] <= 0) {
                continue;
            }
            acc[0] = Math.min(acc[0], bb[0] / (double) fw);
            acc[1] = Math.min(acc[1], bb[1] / (double) fh);
            acc[2] = Math.max(acc[2], 1.0 - (bb[0] + bb[2]) / (double) fw);
            acc[3] = Math.max(acc[3], 1.0 - (bb[1] + bb[3]) / (double) fh);
            found = true;
        }
        return found;
    }

    /**
     * Scan a frame image and return {minX, minY, width, height} of its opaque
     * pixels (alpha > 32, to ignore faint anti-aliasing fringes). Falls back to
     * the whole image for a completely transparent frame.
     */
    private int[] computeOpaqueBounds(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int minx = w, miny = h, maxx = -1, maxy = -1;
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                if ((img.getRGB(px, py) >>> 24) > 32) {
                    if (px < minx) { minx = px; }
                    if (px > maxx) { maxx = px; }
                    if (py < miny) { miny = py; }
                    if (py > maxy) { maxy = py; }
                }
            }
        }
        if (maxx < minx || maxy < miny) {
            // No opaque pixels (degraded/blank frame): use the full image.
            return new int[]{0, 0, w, h};
        }
        return new int[]{minx, miny, maxx - minx + 1, maxy - miny + 1};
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
