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

    // --- Ranged (bow) behavior ---
    // Preferred center-to-center distance the archer tries to hold. A value of
    // -1 marks a melee enemy; ranged enemies are flagged via isRanged().
    private double preferredRange = -1;
    // Farthest distance at which the archer still closes in on the target.
    private double chaseRange = 0;
    // Distance at which the archer backs away to restore bow distance.
    private double backoffRange = 0;

    // True once the archer's current shot animation has released its arrow,
    // so exactly one projectile is spawned per shot.
    private boolean shotReleased = false;

    // Number of consecutive ticks the target must stay within range before the
    // enemy commits to a swing. Prevents thrusting "too early" the instant the
    // target crosses the threshold while still closing in.
    private int lockOnTicks;

    // Counts how many ticks the target has been continuously within range.
    private int rangeTicks = 0;

    // Cooldown ticks to wait after a swing finishes before re-engaging.
    private int attackCooldown;

    // Remaining cooldown ticks (counts down to 0).
    private int cooldown = 0;

    // Number of ticks the enemy must spend in its attack animation before the blow
    // can actually connect. This wind-up creates a telegraph window during which the
    // player can attack and kill the enemy first, instead of taking instant contact
    // damage the moment the swing begins.
    private int attackWindup;

    // Counts how many ticks the current attack animation has been playing.
    private int attackTick = 0;

    // Ensures a single swing deals damage at most once (the moment it connects).
    private boolean hitLandedThisSwing = false;

    // Original spawn location, captured at construction so the enemy can be reset to
    // its starting position and state when the game restarts.
    private final double spawnX;
    private final double spawnY;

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
        this.spawnX = x;
        this.spawnY = y;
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
        // Telegraph the swing for ~12 ticks (~200ms) before the hit lands so the player
        // can react and kill the lancer mid-wind-up. The lancer attack animation is 3
        // frames at speed 8 (~24 ticks total), so the hit must land well inside that
        // window; 12 ticks connects on the 2nd frame while the swing is still playing.
        this.attackWindup = 12;
    }

    /**
     * Overrides how many ticks the target must dwell in reach before this enemy
     * commits to a swing. Lower values make the enemy feel more aggressive.
     *
     * @param ticks new lock-on threshold.
     */
    public void setLockOnTicks(int ticks) {
        this.lockOnTicks = ticks;
    }

    /**
     * Overrides the pause between swings (ticks) after the attack animation ends.
     *
     * @param ticks new cooldown length.
     */
    public void setAttackCooldown(int ticks) {
        this.attackCooldown = ticks;
    }

    /**
     * Overrides the wind-up: how many ticks into the attack animation the blow
     * can connect. Lower values mean less telegraphing, so the enemy is harder
     * to kill mid-swing.
     *
     * @param ticks new wind-up length.
     */
    public void setAttackWindup(int ticks) {
        this.attackWindup = ticks;
    }

    /**
     * Configures the kiting band for a ranged (bow) enemy. The archer holds
     * roughly {@code preferred} pixels of distance, closes in whenever the
     * target drifts beyond {@code chase}, and backs away once the target is
     * within {@code backoff}. Only meaningful when the enemy is flagged
     * ranged via {@link #setRanged(boolean)} (inherited from AnimatedSprite).
     *
     * @param preferred Preferred center-to-center distance to the target.
     * @param chase     Farthest distance the archer will run toward the target.
     * @param backoff   Distance at which the archer starts running away.
     */
    public void setRangedBand(double preferred, double chase, double backoff) {
        this.preferredRange = preferred;
        this.chaseRange = chase;
        this.backoffRange = backoff;
    }

    /**
     * Asks whether the archer's current shot animation should release an arrow
     * on this tick. Returns true exactly once per shot, when the animation
     * reaches the "let go" frame (frame 3 of the shoot sheet, matching the
     * player archer's release timing). No-op for melee enemies.
     *
     * @return true if an arrow should be fired right now.
     */
    public boolean releaseShot() {
        if (!isRanged() || !isAttacking() || shotReleased) {
            return false;
        }
        if (getCurrentFrame() >= 3) {
            shotReleased = true;
            return true;
        }
        return false;
    }

    /**
     * Clears the per-shot release flag. Called by the panel each tick while
     * the archer is not mid-shot so the next draw can release a fresh arrow.
     */
    public void clearShot() {
        shotReleased = false;
    }

    /**
     * Reset this enemy to its initial conditions: move it back to its spawn point,
     * face right, stop any ongoing movement/attack, and clear all AI bookkeeping
     * (lock-on dwell, cooldown, and wind-up counters). Used when the game restarts so
     * a fresh run begins exactly like the first, regardless of how far the enemy had
     * wandered or whether it had been killed previously.
     */
    public void resetToSpawn() {
        setPosition(spawnX, spawnY);
        setDirection(1);
        faceDir = 1;
        faceDirTicks = 0;
        setMoving(false);
        path = null;
        destKey = -1;
        rangeTicks = 0;
        cooldown = 0;
        attackTick = 0;
        hitLandedThisSwing = false;
        shotReleased = false;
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
            // Count the wind-up ticks for this swing so tryLandHit() can decide when
            // the blow is eligible to connect.
            attackTick++;
            setMoving(false);
            rangeTicks = 0;
            return;
        }

        // Not attacking (cooldown or idle): reset the per-swing hit state so the next
        // wind-up can land a fresh blow.
        attackTick = 0;
        hitLandedThisSwing = false;
        clearShot();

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

        // The target's visible-body rectangle (used for both the ranged
        // waypoint and the melee reach check below).
        java.awt.Rectangle targetBody = target.getBodyRectangle();

        // Ranged enemies use the kiting band instead of closing in to melee:
        // close from far away, retreat when cornered close, and stand still to
        // draw and loose an arrow while holding bow distance. They always face
        // the target so the released arrow flies at it.
        if (isRanged()) {
            if (dx != 0) {
                setDirection(dx > 0 ? 1 : -1);
            }
            if (dist > chaseRange) {
               double feetX = (targetBody != null)
                        ? targetBody.x + targetBody.width / 2 : tx;
               double feetY = (targetBody != null)
                        ? targetBody.y + targetBody.height : ty;
               double[] wp = waypointToward(tx, ty, feetX, feetY);
               stepToward(wp[0] - cx, wp[1] - cy, Math.hypot(wp[0] - cx, wp[1] - cy), +1);
            } else if (dist < backoffRange) {
               stepToward(dx, dy, dist, -1);
            } else {
               setMoving(false);
               rangeTicks++;
               if (rangeTicks >= lockOnTicks) {
                   if (attack("attack")) {
                       attackTick = 0;
                       hitLandedThisSwing = false;
                       shotReleased = false;
                       rangeTicks = 0;
                       cooldown = attackCooldown;
                   }
               }
            }
            return;
        }

        // The swing can only connect when the target's VISIBLE-BODY center is
        // inside the enemy's horizontal reach at the enemy's own body level.
        // This is the exact same point the damage check in GamePanel tests
        // (target body center vs. reach box), so a committed swing is
        // guaranteed to land if the player does not move — and the enemy
        // never swings at air when the player is above or below its reach.
        // Note: the frame centers (tx/ty) above must NOT be used here; the
        // padded sprite frame center is offset from the opaque body center
        // (e.g. empty ground below the feet), which caused whiffed swings.
        java.awt.Rectangle reach = getAttackReachBox(target);
        boolean inReach = false;
        if (reach != null && targetBody != null) {
            inReach = reach.contains(targetBody.x + targetBody.width / 2,
                                     targetBody.y + targetBody.height / 2);
        }

        if (dist > attackRange || !inReach) {
            // Chase: head toward the next waypoint on the BFS route to the
            // target's feet tile, so walls are walked AROUND instead of being
            // pushed against. If no route exists (target standing on a blocked
            // tile), fall back to a straight line. Also drop any accumulated
            // lock-on so brief range clips don't trigger.
            double feetX = (targetBody != null)
                    ? targetBody.x + targetBody.width / 2 : tx;
            double feetY = (targetBody != null)
                    ? targetBody.y + targetBody.height : ty;
            double[] wp = waypointToward(tx, ty, feetX, feetY);
            double wdx = wp[0] - cx;
            double wdy = wp[1] - cy;
            stepToward(wdx, wdy, Math.hypot(wdx, wdy), +1);
        } else {
            // In reach: stand still and tick the lock-on counter.
            setMoving(false);
            rangeTicks++;
            if (rangeTicks >= lockOnTicks) {
                // attack() returns false if not actually started, but since
                // we already checked isAttacking() above, a true here begins
                // the swing.
                if (attack("attack")) {
                    // Begin a fresh wind-up for this swing.
                    attackTick = 0;
                    hitLandedThisSwing = false;
                    rangeTicks = 0;
                    cooldown = attackCooldown;
                }
            }
        }
    }

    // Vertical margin (in pixels) added above and below the enemy's sprite
    // frame when building the attack reach box. The map is top-down, so a
    // target a tile or so above/below the enemy is still on the same ground
    // and can be struck. The margin makes the box robust against the small
    // shifts in a target's opaque-body center between its own animation
    // frames (run vs. attack).
    private static final int VERTICAL_REACH_MARGIN = 24;

    /**
     * Moves the enemy one tick toward (sign = +1) or away from (sign = -1)
     * the target, using axis-separated motion so an enemy blocked by
     * water/objects slides along it instead of walking straight through.
     * If it starts on a blocked tile, allow movement so it can escape rather
     * than freeze. Also drops any accumulated lock-on while moving so brief
     * range clips don't trigger a swing.
     *
     * @param dx     Target offset from this enemy's center (x).
     * @param dy     Target offset from this enemy's center (y).
     * @param dist   Center-to-center distance (must be > 0).
     * @param sign   +1 to approach, -1 to retreat.
     */
    // --- Facing hysteresis ---
    // AnimatedSprite.move() flips the sprite's facing based on the sign of the
    // horizontal velocity every tick. When the player weaves left and right
    // near an enemy, the waypoint (and therefore vx) flips sign tick-to-tick,
    // so the enemy visibly flaps back and forth even though it never
    // actually reverses course. updateFacing() only lets the facing change
    // once the new horizontal direction has persisted for
    // FACE_HYSTERESIS_TICKS consecutive ticks; a sub-threshold vx keeps the
    // previous facing. Movement itself is untouched - only the visual
    // facing is smoothed. Ranged enemies are excluded entirely because the
    // archer branch already steers their facing toward the target.
    private static final int FACE_HYSTERESIS_TICKS = 3;
    private static final double FACE_DEADBAND = 0.05;
    private int faceDir = 1;
    private int faceDirTicks = 0;

    private void updateFacing(double vx) {
        int desired;
        if (vx > FACE_DEADBAND) {
            desired = 1;
        } else if (vx < -FACE_DEADBAND) {
            desired = -1;
        } else {
            desired = faceDir; // too small to matter; keep current facing
        }
        if (desired != faceDir) {
            faceDirTicks++;
            if (faceDirTicks >= FACE_HYSTERESIS_TICKS) {
                faceDir = desired;
                faceDirTicks = 0;
            }
        } else {
            faceDirTicks = 0;
        }
        setDirection(faceDir);
    }

    private void stepToward(double dx, double dy, double dist, int sign) {
        double len = (dist == 0) ? 1 : dist;
        double vx = (dx / len) * speed * sign;
        double vy = (dy / len) * speed * sign;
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
        // Override the per-tick facing flip done by move() above with the
        // hysteresis-smoothed facing (melee enemies only).
        if (!isRanged()) {
            updateFacing(vx);
        }
        // If the enemy ends up wedged inside a wall (e.g. the map was
        // regenerated while it was far away), shove it toward the nearest
        // open tile so it can escape instead of freezing forever.
        if (map != null && blocked()) {
            int[] open = map.nearestOpen((int) Math.floor(getFeetY() / GameMap.TILE),
                                         (int) Math.floor(getFeetX() / GameMap.TILE));
            double ox = (open[1] + 0.5) * GameMap.TILE - getFeetX();
            double oy = (open[0] + 0.5) * GameMap.TILE - getFeetY();
            double ol = Math.hypot(ox, oy);
            if (ol > 0.001) {
                move(ox / ol, 0);
                if (blocked()) {
                    setPosition(beforeX, getY());
                }
                move(0, oy / ol);
                if (blocked()) {
                    setPosition(getX(), beforeY);
                }
            }
        }
        setMoving(true);
        rangeTicks = 0;
    }

    // --- Pathfinding state ---
    // Shortest walkable-tile route to the destination, as tile indices
    // (row * TILE_COLS + col), excluding the enemy's current tile.
    private int[] path = null;
    private int pathIndex = 0;
    private int destKey = -1;
    private int pathTicks = 0;

    // Re-plan budget: recompute the route when the destination tile changes,
    // when the current waypoint is reached, or at most every ~0.5s (30 ticks)
    // so the enemy tracks a moving player without pathfinding every tick.
    private static final int PATH_REPLAN_TICKS = 30;

    /**
     * Computes the waypoint the enemy should head toward this tick: the next
     * tile along a BFS shortest path around obstacles, or the target's feet
     * directly when no route exists (or the enemy is already on top of it).
     *
     * @param tx Target center x in world pixels.
     * @param ty Target center y in world pixels.
     * @param feetX Target feet x (body center bottom).
     * @param feetY Target feet y.
     * @return A double[2] world-space waypoint {x, y}.
     */
    private double[] waypointToward(double tx, double ty, double feetX, double feetY) {
        GameMap map = this.map;
        if (map == null) {
            return new double[]{tx, ty};
        }
        int cols = map.getTileCols();
        int rows = map.getTileRows();
        int fc = (int) Math.floor(feetX / GameMap.TILE);
        int fr = (int) Math.floor(feetY / GameMap.TILE);

        // The route must start on a walkable tile. If the enemy is wedged into
        // a wall (e.g. the map was regenerated while it was far away), spiral
        // to the nearest open tile so BFS still finds a way out.
        int[] open = map.nearestOpen((int) Math.floor(getFeetY() / GameMap.TILE),
                                     (int) Math.floor(getFeetX() / GameMap.TILE));
        int sr = open[0];
        int sc = open[1];

        // Snap the destination to the nearest walkable tile to the player's
        // feet so the route always ends where the enemy can actually stand.
        // The player's raw feet tile may be a building or border tile that
        // the BFS cannot route into; falling back to a straight line there
        // made the enemy lunge into walls when the player hugged one.
        int[] dest = map.nearestOpen(fr, fc);
        int dr = dest[0];
        int dc = dest[1];

        // Already on the goal tile: no route needed, head straight for the
        // player (they are within one tile of each other).
        if (sr == dr && sc == dc) {
            path = null;
            destKey = -1;
            return new double[]{tx, ty};
        }

        int key = dr * cols + dc;
        boolean reached = path != null && pathIndex < path.length && path[pathIndex] == key;
        if (!reached && (path == null || pathIndex >= path.length
                || key != destKey || pathTicks >= PATH_REPLAN_TICKS)) {
            path = bfsPath(cols, rows, sr, sc, dr, dc);
            pathIndex = 0;
            destKey = (path != null) ? key : -1;
            pathTicks = 0;
        } else {
            pathTicks++;
        }

        if (path != null && pathIndex < path.length) {
            // Advance past every waypoint the enemy has effectively reached:
            // either its feet stand on that tile, or it is within a small
            // radius of the tile center. The radius adds hysteresis — when
            // the enemy is wedged at a corner, its feet tile can flip back
            // and forth across a boundary, which used to make the target
            // flip between two consecutive waypoints (the "turn back and
            // forth" loop). Counting a waypoint as passed while the enemy is
            // still near its center stops that oscillation. The radius must
            // stay under 0.5*TILE so an unreached next waypoint (always
            // >= 0.5 tiles away) is never skipped.
            final double passRadius = 0.40 * GameMap.TILE;
            double efX = getFeetX();
            double efY = getFeetY();
            while (pathIndex < path.length) {
                int idx = path[pathIndex];
                if (idx == sc * cols + sr) {
                    pathIndex++;
                    continue;
                }
                double wx = (idx % cols + 0.5) * GameMap.TILE;
                double wy = (idx / cols + 0.5) * GameMap.TILE;
                if (Math.hypot(wx - efX, wy - efY) <= passRadius) {
                    pathIndex++;
                    continue;
                }
                break;
            }
            if (pathIndex < path.length) {
                int idx = path[pathIndex];
                int wc = idx % cols;
                int wr = idx / cols;
                return new double[]{(wc + 0.5) * GameMap.TILE,
                                    (wr + 0.5) * GameMap.TILE};
            }
        }
        return new double[]{tx, ty};
    }

    // BFS (4-directional) over the walkable tiles from the enemy's feet tile to
    // the destination tile. Returns the route excluding the start tile, or null
    // when the destination is unreachable. The map is small (< ~25x18 tiles), so
    // plain BFS with an int queue is plenty fast for per-tick AI.
    private int[] bfsPath(int cols, int rows, int sr, int sc, int gr, int gc) {
        if (map.isTileBlocked(sr, sc) || map.isTileBlocked(gr, gc)) {
            return null;
        }
        int n = cols * rows;
        int[] parent = new int[n];
        java.util.Arrays.fill(parent, -1);
        int[] queue = new int[n];
        int head = 0, tail = 0;
        int start = sr * cols + sc;
        int goal = gr * cols + gc;
        parent[start] = start;
        queue[tail++] = start;
        int[] DR = {-1, 1, 0, 0};
        int[] DC = {0, 0, -1, 1};
        while (head < tail) {
            int cur = queue[head++];
            int cr = cur / cols;
            int cc = cur % cols;
            for (int d = 0; d < 4; d++) {
                int nr = cr + DR[d];
                int nc = cc + DC[d];
                if (nr < 1 || nr >= rows - 1 || nc < 1 || nc >= cols - 1) {
                    continue; // never route through the water border
                }
                int ni = nr * cols + nc;
                if (parent[ni] != -1 || map.isTileBlocked(nr, nc)) {
                    continue;
                }
                parent[ni] = cur;
                if (ni == goal) {
                    // Reconstruct the route (excluding the start tile).
                    int len = 0;
                    for (int t = ni; t != start; t = parent[t]) {
                        len++;
                    }
                    int[] route = new int[len];
                    for (int t = ni, i = len - 1; i >= 0; i--, t = parent[t]) {
                        route[i] = t;
                    }
                    return route;
                }
                queue[tail++] = ni;
            }
        }
        return null; // unreachable
    }

    // World-space feet point (center-x, box-bottom) — matches the convention
    // GameMap.findSpawn uses, so pathfinding routes around the same footprint
    // the collision system tests.
    private double getFeetX() {
        return getX() + getScaledWidth() / 2.0;
    }

    private double getFeetY() {
        // Visible feet = the bottom of this sprite's own collision box, i.e.
        // 1 - bottomInset of ITS art (was a hardcoded 0.71 = the warrior's
        // value, which put the lancer's pathfinding anchor ~10px below its
        // actual feet and made it route into tiles it could never stand on).
        double[] ins = getCollisionInsets();
        return getY() + getScaledHeight() * (1.0 - ins[3]);
    }

    /**
     * The enemy's effective attack hitbox: its full sprite frame, extended
     * by {@link #attackRange} beyond the edge facing the target, plus a
     * {@link #VERTICAL_REACH_MARGIN} band above and below the frame.
     *
     * <p>The box spans the enemy's own frame as well, so a target whose body
     * center is within {@link #attackRange} of the enemy's center is always
     * inside — and because the enemy only swings when the center-to-center
     * distance is at most {@link #attackRange}, a committed swing is
     * guaranteed to connect if the target does not move.
     *
     * <p>Importantly, this uses the sprite's stable frame position and size
     * ({@code getX/getY/getScaledWidth/getScaledHeight}) rather than the
     * animation-dependent {@link #getBodyRectangle()}, so the box is
     * <em>identical</em> at swing-decision time (idle/run animation) and at
     * hit-land time (attack animation). This eliminates the class of bug
     * where the opaque-body bounds shift between frames and a valid swing
     * whiffs.
     *
     * @param target The sprite to measure reach toward (usually the player).
     * @return The reach rectangle in world space, or null if the target's
     *         body is unavailable.
     */
    public java.awt.Rectangle getAttackReachBox(AnimatedSprite target) {
        if (target == null) {
            return null;
        }
        java.awt.Rectangle targetBody = target.getBodyRectangle();
        if (targetBody == null) {
            return null;
        }
        double ecx = getX() + getScaledWidth() / 2.0;
        double tcx = targetBody.getX() + targetBody.getWidth() / 2.0;
        int dir = (tcx < ecx) ? -1 : 1;
        int bx = (int) Math.round(getX());
        int by = (int) Math.round(getY());
        int bw = (int) Math.round(getScaledWidth());
        int bh = (int) Math.round(getScaledHeight());
        int reach = Math.max(1, (int) Math.round(attackRange));
        int x = (dir == 1) ? bx : bx - reach;
        int w = bw + reach;
        int y = by - VERTICAL_REACH_MARGIN;
        int h = bh + 2 * VERTICAL_REACH_MARGIN;
        return new java.awt.Rectangle(x, y, w, h);
    }

    /**
     * Signals whether this enemy's current attack should deal damage on this tick.
     * Returns true exactly once per swing, and only after the wind-up delay
     * ({@link #attackWindup}) has elapsed while the attack animation is playing.
     * Because the swing is telegraphed for a noticeable window before it connects,
     * the player has a fair chance to strike the enemy down first. The caller is
     * still responsible for checking range/overlap before applying damage.
     *
     * @return true if the blow connects on this tick, false otherwise.
     */
    public boolean tryLandHit() {
        // Ranged enemies never deal contact damage; their arrows (spawned by
        // the panel on releaseShot) are what hurt the player.
        if (isRanged()) {
            return false;
        }
        if (!isAttacking() || hitLandedThisSwing) {
            return false;
        }
        if (attackTick >= attackWindup) {
            hitLandedThisSwing = true;
            return true;
        }
        return false;
    }
    
        // Default fraction of the frame trimmed OFF each measured collision
        // inset to make the enemy's wall box SMALLER than its visible body.
        // 0.10 of 112px ≈ 11px per side, leaving a body box of roughly
        // 0.20-0.24 of the frame (≈ 17x27px for a 112px-tall enemy). The full
        // art box was ≈ 32x43px, which left under 3px of clearance in a
        // one-tile (48px) corridor, so enemies snagged on the far wall of the
        // gap they were routing through. This box clears any single-tile-wide
        // opening with room to spare while still hugging walls closely enough
        // to look natural (enemies are passive chasers, so the loose visual
        // overlap at corners is not noticeable). Per-enemy overrides are set
        // via setBoxShrink (the lancer uses a tighter box since its thin body
        // fits through even narrower spots).
        private static final double BOX_SHRINK_FRACTION = 0.10;
        private double boxShrink = BOX_SHRINK_FRACTION;

        /**
         * Overrides how much of this enemy's frame is trimmed off when testing
         * wall collision. Larger values give a smaller box, so the enemy can
         * slip through tighter gaps (and snags less on wall corners).
         *
         * @param fraction extra inset fraction, added on top of the art insets.
         */
        public void setBoxShrink(double fraction) {
            this.boxShrink = fraction;
        }

        /**
         * True if any part of this enemy's body stands on a blocked tile in the
         * world map. Delegating to GameMap.isBodyBlocked tests the sprite's full
         * (inset) box against every tile it overlaps, so walls block the enemy from
         * all four directions — including from below. Always false when no map is
         * installed.
         *
         * @return whether the current position is non-walkable.
         */
        private boolean blocked() {
            if (map == null) {
                return false;
            }
            // Use this enemy's own art-measured insets (union of idle + run
            // frames, so the box contains the body in every walking pose).
            // Each inset is then enlarged by boxShrink, which shrinks
            // the tested box on all four sides: in isBodyBlocked a larger inset
            // pushes an edge inward. The player keeps the full measured box;
            // only enemies get the tighter footprint.
            double[] ins = getCollisionInsets();
            return map.isBodyBlocked(getX(), getY(),
                    getScaledWidth(), getScaledHeight(),
                    ins[0] + boxShrink,
                    ins[1] + boxShrink,
                    ins[2] + boxShrink,
                    ins[3] + boxShrink);
        }
    }
