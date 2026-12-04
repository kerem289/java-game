/**
 * Enemy class
 * A simple AI-driven AnimatedSprite. The enemy chases a target (the player)
 * while out of melee range and plays its "run" animation. Once it is close
 * enough, it stops and triggers a one-shot "attack" animation. After the
 * attack finishes it resumes chasing, producing a repeating chase/attack
 * behavior pattern.
 *
 * @author Purdue CS
 * @version November 29, 2026
 */
class Enemy extends AnimatedSprite {

    // The world this enemy collides against; may be null for an open arena.
    private final GameMap map;

    // Pixels the enemy moves per update tick while chasing.
    private final double speed;

    // Distance (center-to-center, in pixels) at which the enemy starts attacking.
    private final double attackRange;

    // Number of consecutive ticks the target must stay within range before the
    // enemy commits to a swing. Prevents thrusting "too early" the instant the
    // target crosses the threshold while still closing in.
    private final int lockOnTicks;

    // Counts how many ticks the target has been continuously within range.
    private int rangeTicks = 0;

    // Cooldown ticks to wait after a swing finishes before re-engaging.
    private final int attackCooldown;

    // Remaining cooldown ticks (counts down to 0).
    private int cooldown = 0;

    /**
     * Creates an enemy backed by the given sprite-sheet animations.
     *
     * @param idlePath  Path to the idle sprite sheet.
     * @param runPath   Path to the run sprite sheet.
     * @param attackPath Path to the (one-shot) attack sprite sheet.
     * @param map       The world to collide against (may be null).
     * @param x         Starting x position.
     * @param y         Starting y position.
     * @param displayHeight Rendered height; width scales proportionally.
     * @param speed     Chase speed in pixels per tick.
     * @param attackRange Distance at which the enemy begins attacking.
     */
    public Enemy(String idlePath, String runPath, String attackPath, GameMap map,
                 int x, int y, int displayHeight, double speed, double attackRange) {
        super(idlePath, "idle", x, y, displayHeight);
        addAnimation("run", runPath, displayHeight);
        addAnimation("attack", attackPath, displayHeight);
        setStateAnimations("idle", "run");
        setNonLooping("attack");
        this.map = map;
        this.speed = speed;
        this.attackRange = attackRange;
        // Require the target to stay in range for ~6 ticks (~100ms) before swinging,
        // and pause ~18 ticks (~300ms) between swings. This makes the lancers feel
        // deliberate instead of twitchy.
        this.lockOnTicks = 6;
        this.attackCooldown = 18;
    }

    /**
     * Advances the enemy's behavior by one tick toward the given target.
     * The enemy approaches the target until it is within {@link #attackRange};
     * once in range it must hold position for {@link #lockOnTicks} before
     * committing to a swing, then waits {@link #attackCooldown} ticks after the
     * swing finishes before re-engaging. Movement is skipped while an attack is
     * in progress so the swing animation reads cleanly.
     *
     * @param target The sprite the enemy pursues (usually the player).
     */
    public void updateAI(AnimatedSprite target) {
        if (target == null) {
            setMoving(false);
            return;
        }

        // Freeze movement during an active attack; reset dwell counter so the
        // enemy re-locks-on after each swing instead of chaining instantly.
        if (isAttacking()) {
            setMoving(false);
            rangeTicks = 0;
            return;
        }

        // Count down cooldown after a swing before re-engaging.
        if (cooldown > 0) {
            cooldown--;
            setMoving(false);
            return;
        }

        // Use sprite centers so range is independent of sprite size.
        double cx = getX() + getScaledWidth() / 2.0;
        double cy = getY() + getScaledHeight() / 2.0;
        double tx = target.getX() + target.getScaledWidth() / 2.0;
        double ty = target.getY() + target.getScaledHeight() / 2.0;

        double dx = tx - cx;
        double dy = ty - cy;
        double dist = Math.hypot(dx, dy);

        if (dist > attackRange) {
            // Chase: normalized direction * speed, facing set by move().
            // Also drop any accumulated lock-on so brief range clips don't trigger.
            double len = (dist == 0) ? 1 : dist;
            double vx = (dx / len) * speed;
            double vy = (dy / len) * speed;
            // Axis-separated movement so an enemy blocked by water/objects slides
            // along it instead of walking straight through. If it starts on a
            // blocked tile, allow movement so it can escape rather than freeze.
            boolean wasBlocked = blocked();
            double beforeX = getX();
            double beforeY = getY();
            move(vx, 0);
            if (blocked() && !wasBlocked) {
                setPosition(beforeX, getY());
            }
            move(0, vy);
            if (blocked() && !wasBlocked) {
                setPosition(getX(), beforeY);
            }
            setMoving(true);
            rangeTicks = 0;
        } else {
            // In range: stand still and tick the lock-on counter.
            setMoving(false);
            rangeTicks++;
            if (rangeTicks >= lockOnTicks) {
                // attack() returns false if not actually started, but since we
                // already checked isAttacking() above, a true here begins the swing.
                if (attack("attack")) {
                        rangeTicks = 0;
                        cooldown = attackCooldown;
                    }
                }
            }
        }
    
        /**
         * True if this enemy's feet (centre-bottom of the sprite) stand on a blocked
         * tile in the world map. Always false when no map is installed.
         *
         * @return whether the current position is non-walkable.
         */
        private boolean blocked() {
            if (map == null) {
                return false;
            }
            double fx = getX() + getScaledWidth() / 2.0;
            double fy = getY() + getScaledHeight() * 0.85;
            return map.isBlocked(fx, fy);
        }
    }
