import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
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

    // Enemy sprites that chase and attack the player (the active wave).
    private final ArrayList<Enemy> enemies = new ArrayList<>();

    // --- Level progression ---
    // Current wave number. Each cleared level advances it by one, and the next
    // wave spawns one more enemy than the previous (level 1 -> 2, level 2 -> 3, ...).
    // Every wave is harder than the last: more enemies, faster lancers, and
    // growing Red Warrior representation (from level 2 on).
    private int level = 1;

    // The run is capped: clearing the final level's wave wins the game instead of
    // spawning another, larger wave.
    private static final int MAX_LEVELS = 4;

    // Ticks remaining on the "Level Cleared" intermission banner. When it hits
    // zero, the timer spawns the next wave and play resumes.
    private int bannerTicks = 0;
    private static final int BANNER_DURATION = 150; // ~2.5 s at 60 fps

    // Factory Main supplies so the panel can mint fresh enemies for each wave
    // without hard-coding enemy details here.
    private EnemyFactory enemyFactory;

    // Display height of spawned enemies, used to size findSpawn footprint checks.
    private int enemyHeight = 96;

    /**
     * Creates a new enemy at the given world position. Supplied by Main so the
     * panel can build level waves with the project's enemy configuration.
     */
    @FunctionalInterface
    interface EnemyFactory {
        /**
         * Creates an enemy of the given type at the given world position.
         *
         * @param type  "lancer", "archer" (the Black Archer ranged enemy), or
         *              "warrior" (the Red Warrior opponent).
         * @param level The wave being spawned, so Main can scale stats per level.
         */
        Enemy create(int x, int y, String type, int level);
    }

    /**
     * Registers the factory used to spawn enemies for each level wave.
     *
     * @param factory       Builds an enemy at the requested world position.
     * @param displayHeight The enemy's display height (for walkable-tile checks).
     */
    public void setEnemyFactory(EnemyFactory factory, int displayHeight) {
        this.enemyFactory = factory;
        this.enemyHeight = displayHeight;
    }

    // Enemies killed during this run; restored on restart.
    private final ArrayList<Enemy> deadEnemies = new ArrayList<>();

    // Every enemy ever registered (alive + dead), so a full reset can return each to
    // its spawn and rebuild the active lists without losing references.
    private final ArrayList<Enemy> allEnemies = new ArrayList<>();

    // Arrows currently in flight, fired by the archer character.
    private final ArrayList<Arrow> arrows = new ArrayList<>();

    // True once the archer's current shot animation has released its arrow,
    // so exactly one projectile is spawned per K-press.
    private boolean arrowSpawned = false;

    // The single player-controlled sprite (the one currently on screen).
    private AnimatedSprite player;

    // Alternate character the player can swap into with Q (and back).
    // When set, pressing Q toggles between "player" and this sprite.
    private AnimatedSprite altPlayer;

    // The original character, so a restart always begins with it.
    private AnimatedSprite originalPlayer;

    // Player's initial spawn position, captured in setPlayer, used to reset on restart.
    private double playerSpawnX;
    private double playerSpawnY;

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

    // Player health: starts at 3, game over at 0.
    private int playerHealth = 3;
    private static final int MAX_HEALTH = 3;

    // Remaining invincibility ticks after taking a hit (prevents rapid multi-hits).
    private int invincibilityTicks = 0;
    private static final int INVINCIBILITY_DURATION = 60; // ~1 second at 60fps

    // High-level screens the panel can show. The game starts on the title
    // screen and only advances to PLAYING once the user starts (Enter/Space or
    // clicking the button). GAME_OVER is shown when health reaches 0.
    private enum GameState { TITLE, PLAYING, LEVEL_CLEAR, GAME_OVER, VICTORY }
    private GameState state = GameState.TITLE;

    // Background music: a single track (menu.wav) loops for the entire game,
    // from the title screen through gameplay to the end screens.
    private final MusicPlayer musicPlayer = new MusicPlayer();

    // Starts the single soundtrack if it is not already playing.
    private void updateMusic(GameState s) {
        musicPlayer.play("menu");
    }

    // Name of the game, shown large at the top of the title screen.
    private static final String GAME_NAME = "The Courageous Shall Survive";

    // Bounds of the "Start" button on the title screen, computed each paint so it
    // stays centred if the panel is resized; also used for click/hover hit-testing.
    private Rectangle startButton = new Rectangle();

    // Track the mouse position so the Start button can highlight on hover.
    private Point mousePos = new Point();

    public GamePanel(Color color) {
        sprites = new ArrayList<>();
        setFocusable(true);
        setBackground(color);

        // Track WASD (and arrow keys) presses for continuous movement.
        // K triggers a one-shot attack; H skips to the next level.
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int code = e.getKeyCode();

                // On the title screen, Enter or Space starts the game and swallows
                // the press so it does not leak into gameplay input.
                if (state == GameState.TITLE) {
                    if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE
                            || code == KeyEvent.VK_H) {
                        startGame();
                    }
                    return;
                }

                // On the game-over or victory screen, Enter or Space restarts.
                if (state == GameState.GAME_OVER || state == GameState.VICTORY) {
                    if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
                        startGame();
                    }
                    return;
                }

                // A code already present in pressedKeys is an OS auto-repeat,
                // so only react to the very first press of K / H / Q.
                boolean firstPress = !pressedKeys.contains(code);

                if (firstPress) {
                    if (code == KeyEvent.VK_K) {
                        attackQueued = true;
                    } else if (code == KeyEvent.VK_H) {
                        skipLevel();
                    } else if (code == KeyEvent.VK_Q) {
                        switchCharacter();
                    }
                }
                pressedKeys.add(code);
            }

            @Override
            public void keyReleased(KeyEvent e) {
                pressedKeys.remove(e.getKeyCode());
            }
        });

        // Mouse support for the title screen: hovering highlights the Start button
        // and clicking it (anywhere on the button) starts the game.
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (state == GameState.TITLE && startButton.contains(e.getPoint())) {
                    startGame();
                }
            }
        });
        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                mousePos = e.getPoint();
                // Change the cursor to a hand over the button so it reads as clickable.
                setCursor(startButton.contains(mousePos)
                        ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                        : Cursor.getDefaultCursor());
            }
        });

        // Sets a basic timer that updates the player and calls repaint on a set interval.
        // Game logic only runs while PLAYING; the title screen just repaints to keep
        // the hover/blink effects alive.
        new Timer(16, e -> {
            if (state == GameState.PLAYING) {
                updatePlayer();
                for (Enemy en : enemies) {
                    en.updateAI(player);
                }
                // Enemy archers loose their arrow at the let-go frame of their
                // shot animation, exactly one per draw (same timing as the
                // player's own archer release). The arrow is aimed at the
                // player's body center, so it flies in a straight line at the
                // player even when the player stands in a different vertical
                // lane than the archer (a purely horizontal flight would sail
                // over/under and never connect).
                for (Enemy en : enemies) {
                    if (en.releaseShot()) {
                        int size = 16;
                        double ax = (en.getDirection() == 1)
                                ? en.getX() + en.getScaledWidth()
                                : en.getX() - size;
                        double ay = en.getY() + en.getScaledHeight() / 3.0;
                        double aimX = ax + en.getDirection() * 100;
                        double aimY = ay;
                        if (player != null) {
                            Rectangle pb = player.getBodyRectangle();
                            if (pb != null) {
                                aimX = pb.getX() + pb.getWidth() / 2.0;
                                aimY = pb.getY() + pb.getHeight() / 2.0;
                            }
                        }
                        arrows.add(new Arrow(ax, ay, aimX, aimY, true));
                    }
                }
                updateArrows();
                combatTick();
                // Defeating every enemy clears the level and starts the
                // intermission banner; the next (larger, harder) wave spawns
                // when it runs out. Clearing the final level wins the game
                // instead. combatTick may have flipped us to GAME_OVER this
                // tick, so only advance while still PLAYING.
                if (state == GameState.PLAYING && enemies.isEmpty()) {
                    if (level >= MAX_LEVELS) {
                        setState(GameState.VICTORY);
                    } else {
                        levelCleared();
                    }
                }
            } else if (state == GameState.LEVEL_CLEAR) {
                bannerTicks--;
                if (bannerTicks <= 0) {
                    level++;
                    // Each level starts on a freshly regenerated map (done in
                    // place so the enemies' collision references stay valid).
                    // The field layout may change under the player's feet, so
                    // everyone is returned to the (constant) base spawn first.
                    if (map != null) {
                        map.regenerate(level);
                    }
                    resetPlayersToBase();
                    spawnWave(level);
                    updateCamera();
                    setState(GameState.PLAYING);
                }
            }
            repaint();
        }).start();

        // Start the single soundtrack immediately.
        updateMusic(state);
    }

    // Central point for state changes: keeps the single soundtrack running
    // across all screens.
    private void setState(GameState s) {
        if (s == state) {
            return;
        }
        state = s;
        updateMusic(s);
    }

    // Transition from the title screen into gameplay. Clears any held keys so a
    // key used to start (e.g. Space) does not carry over into movement, and grabs
    // focus so subsequent WASD/K presses are received.
    private void startGame() {
        pressedKeys.clear();
        attackQueued = false;
        playerHealth = MAX_HEALTH;
        invincibilityTicks = 0;

        // A new run always starts with the original character.
        if (originalPlayer != null) {
            player = originalPlayer;
        }

        // Reset the player (and the alternate, if any) to their initial spawn
        // and clear any mid-swing attack state.
        if (player != null) {
            player.setPosition(playerSpawnX, playerSpawnY);
            player.setDirection(1);
            player.setMoving(false);
            player.resetAnimationState();
        }
        if (altPlayer != null && altPlayer != player) {
            altPlayer.setPosition(playerSpawnX, playerSpawnY);
            altPlayer.setDirection(1);
            altPlayer.setMoving(false);
            altPlayer.resetAnimationState();
        }

        // Full enemy reset: a new run always starts at level 1 with a fresh
        // first wave, so drop every enemy from the previous run and re-spawn
        // wave 1 through the factory.
        sprites.clear();
        if (player != null) {
            sprites.add(player);
        }
        enemies.clear();
        deadEnemies.clear();
        allEnemies.clear();
        arrows.clear();
        level = 1;
        // A new run begins on a fresh level-1 map.
        if (map != null) {
            map.regenerate(1);
        }
        spawnWave(level);

        // Recenter the camera on the reset player.
        updateCamera();

        setState(GameState.PLAYING);
        setCursor(Cursor.getDefaultCursor());
        requestFocusInWindow();
        repaint();
    }

    // Designate the sprite that responds to WASD input. Records the player's spawn so
    // a restart can return it to its starting position.
    public void setPlayer(AnimatedSprite p) {
        this.player = p;
        this.originalPlayer = p;
        this.playerSpawnX = p.getX();
        this.playerSpawnY = p.getY();
        requestFocusInWindow();
    }

    /*
     * Register the alternate character used by the Q key. It is parked at the
     * main player's spawn but is NOT added to the sprite list, so only one
     * character exists in the world at a time. It enters the list only when Q
     * swaps it in (see switchCharacter).
     */
    public void setAltPlayer(AnimatedSprite alt) {
        this.altPlayer = alt;
        if (player != null) {
            alt.setPosition(player.getX(), player.getY());
        }
    }

    /*
     * Toggle between the main player and the alternate character (Q key).
     * The incoming character inherits the outgoing one's position, facing,
     * movement state, and health context, so the game continues seamlessly.
     * Only active while PLAYING, and ignored if the outgoing character is
     * mid-attack so a swing is never cut short.
     */
    private void switchCharacter() {
        if (state != GameState.PLAYING || altPlayer == null || player == null) {
            return;
        }
        if (player.isAttacking()) {
            return; // Don't interrupt an in-progress swing.
        }

        AnimatedSprite outgoing = player;
        // Coming from the original character -> go to the alternate;
        // coming from the alternate -> go back to the original.
        AnimatedSprite incoming = (outgoing == originalPlayer) ? altPlayer : originalPlayer;
        if (incoming == null || incoming == outgoing) {
            return;
        }

        // Carry the current position and facing over to the new character.
        incoming.setPosition(outgoing.getX(), outgoing.getY());
        incoming.setDirection(outgoing.getDirection());

        // Swap references, and swap them inside the sprite list too so that
        // exactly one of the two characters is present in the world.
        player = incoming;
        int idx = sprites.indexOf(outgoing);
        if (idx >= 0) {
            sprites.set(idx, incoming);
        } else {
            sprites.add(incoming);
        }

        // Re-sync movement: if keys are still held, the new sprite should run;
        // otherwise it returns to idle.
        boolean stillMoving = pressedKeys.contains(KeyEvent.VK_A)
                || pressedKeys.contains(KeyEvent.VK_D)
                || pressedKeys.contains(KeyEvent.VK_W)
                || pressedKeys.contains(KeyEvent.VK_S)
                || pressedKeys.contains(KeyEvent.VK_LEFT)
                || pressedKeys.contains(KeyEvent.VK_RIGHT)
                || pressedKeys.contains(KeyEvent.VK_UP)
                || pressedKeys.contains(KeyEvent.VK_DOWN);
        incoming.setMoving(stillMoving);
        if (!stillMoving) {
            incoming.resetAnimationState();
        }

        // Reset the outgoing character's state. It is no longer in the sprite
        // list, so it is not drawn until Q switches it back in.
        outgoing.setMoving(false);
        outgoing.resetAnimationState();

        updateCamera();
    }

    // Install the scrolling world. Once set, the camera follows the player and the
    // map's collision grid constrains movement.
    public void setMap(GameMap m) {
        this.map = m;
    }

    // Park the active player (and the alternate, if it exists) back at the base
    // spawn and clear any movement/attack state. Used when the map is regenerated
    // under their feet, since their previous position may now be blocked.
    private void resetPlayersToBase() {
        if (player != null) {
            player.setPosition(playerSpawnX, playerSpawnY);
            player.setDirection(1);
            player.setMoving(false);
            player.resetAnimationState();
        }
        if (altPlayer != null && altPlayer != player) {
            altPlayer.setPosition(playerSpawnX, playerSpawnY);
            altPlayer.setDirection(1);
            altPlayer.setMoving(false);
            altPlayer.resetAnimationState();
        }
    }

    // Method to add sprites to the game panel
    public void addSprite(Sprite s) {
        this.sprites.add(s);
    }

    // Register an enemy: it is drawn via the sprite list and updated each tick.
    public void addEnemy(Enemy e) {
        this.enemies.add(e);
        this.sprites.add(e);
        this.allEnemies.add(e);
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
            if (player.attack("attack")) {
                arrowSpawned = false;
            }
        }

        // A ranged character releases the arrow at the "let go" frame of the
        // shot animation (frame 3 of Archer_Shoot) so the projectile leaves the
        // bow exactly as the archer releases it, not during the wind-up frames.
        // Exactly one arrow is spawned per shot. The player's archer always
        // shoots straight forward (horizontal, in the facing direction); it
        // does NOT aim at enemies in other vertical lanes, unlike enemy archers
        // which track the player's body center.
        if (player.isAttacking() && player.isRanged() && !arrowSpawned
                && player.getCurrentFrame() >= 3) {
            arrowSpawned = true;
            int size = 16;
            double ax = (player.getDirection() == 1)
                    ? player.getX() + player.getScaledWidth()
                    : player.getX() - size;
            double ay = player.getY() + player.getScaledHeight() / 3.0;
            double aimX = ax + player.getDirection() * 100;
            double aimY = ay;
            arrows.add(new Arrow(ax, ay, aimX, aimY, false));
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
     * True if any part of the player's body lies on a blocked map tile.
     * Delegating to GameMap.isBodyBlocked tests the sprite's full (inset) box
     * against every tile it overlaps, so walls block the player from all four
     * directions — including from below, where the old feet-only check let the
     * body get on top of a wall tile. When there is no map installed, this never
     * blocks so the panel still works as a plain flat arena.
     */
    private boolean playerBlocked() {
        if (map == null) {
            return false;
        }
        return map.isBodyBlocked(player.getX(), player.getY(),
                player.getScaledWidth(), player.getScaledHeight());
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

    /*
     * Combat resolution each tick:
     * - Player attack hitbox kills enemies in a single blow.
     * - Enemy attack (body overlap while attacking) damages the player by 1 heart.
     * - Invincibility frames prevent rapid multi-hits.
     */
    /*
     * Advance every arrow in flight and resolve hits. An arrow dies when its
     * lifetime expires (it has traveled its full distance), when it leaves the
     * world, or when it strikes an enemy (which kills the enemy on the spot).
     */
    private void updateArrows() {
        if (arrows.isEmpty()) {
            return;
        }
        int worldW = (map != null) ? map.getWorldWidth() : 0;
        int worldH = (map != null) ? map.getWorldHeight() : 0;

        Iterator<Arrow> it = arrows.iterator();
        while (it.hasNext()) {
            Arrow arrow = it.next();
            arrow.update();

            if (!arrow.isAlive()) {
                it.remove();
                continue;
            }

            // Despawn if the arrow has flown off the world (belt-and-suspenders
            // alongside the lifetime so it can never linger out of sight).
            Rectangle b = arrow.getBounds();
            if (worldW > 0 && (b.x + b.width < 0 || b.x > worldW
                    || b.y + b.height < 0 || b.y > worldH)) {
                arrow.kill();
                it.remove();
                continue;
            }

            if (arrow.isHostile()) {
                // Enemy arrows strike the player, respecting invincibility
                // frames so one tick never chains two hits.
                if (player != null && invincibilityTicks <= 0) {
                    Rectangle playerBody = player.getBodyRectangle();
                    if (playerBody != null && b.intersects(playerBody)) {
                        arrow.kill();
                        playerHealth--;
                        invincibilityTicks = INVINCIBILITY_DURATION;
                        if (playerHealth <= 0) {
                            setState(GameState.GAME_OVER);
                        }
                        it.remove();
                        continue;
                    }
                }
            } else {
                // Check for a hit against any living enemy.
                boolean hit = false;
                Iterator<Enemy> eit = enemies.iterator();
                while (eit.hasNext() && !hit) {
                    Enemy en = eit.next();
                    // Use the tight opaque-body rectangle so the arrow only
                    // connects with the visible character, not the empty frame
                    // padding above/below it.
                    Rectangle enemyBody = en.getBodyRectangle();
                    if (enemyBody != null && b.intersects(enemyBody)) {
                        // Single blow kills the enemy.
                        eit.remove();
                        sprites.remove(en);
                        deadEnemies.add(en);
                        arrow.kill();
                        hit = true;
                    }
                }
                if (hit) {
                    it.remove();
                }
            }
        }
    }

    private void combatTick() {
        // Decrement invincibility countdown.
        if (invincibilityTicks > 0) {
            invincibilityTicks--;
        }

        // Player attacks: check if the player's hitbox intersects any enemy's body.
        // Ranged characters (the archer) deal damage via their flying arrows
        // (resolved in updateArrows), so their attack animation carries no
        // body-attached hitbox and is skipped here.
        if (player != null && player.isAttacking() && !player.isRanged()) {
            Rectangle playerHit = player.getCurrentHitbox();
            if (playerHit != null) {
                Iterator<Enemy> it = enemies.iterator();
                while (it.hasNext()) {
                    Enemy en = it.next();
                    // Tight opaque-body rectangle in world space, so a swing
                    // only kills the enemy when it truly overlaps the visible
                    // body (not the padded sprite frame above/below it).
                    Rectangle enemyBody = en.getBodyRectangle();
                    if (enemyBody != null && playerHit.intersects(enemyBody)) {
                        // Single blow kills the enemy.
                        it.remove();
                        sprites.remove(en);
                        deadEnemies.add(en);
                    }
                }
            }
        }

        // Enemy attacks: damage is applied only when an enemy's attack actually
        // "lands", which happens after the enemy has committed to its swing and
        // played through its wind-up frames (see Enemy#tryLandHit). This delay gives
        // the player a fair window to strike the enemy first. We still require the
        // enemy to remain overlapping the player at the moment the blow connects.
        if (player != null && invincibilityTicks <= 0) {
            Rectangle playerBody = player.getBodyRectangle();
            if (playerBody != null) {
                // Player's visible-body center; the blow only connects when this
                // point is inside the enemy's reach box, matching the check the
                // enemy used to decide whether to swing.
                int pcx = playerBody.x + playerBody.width / 2;
                int pcy = playerBody.y + playerBody.height / 2;
                for (Enemy en : enemies) {
                    // tryLandHit returns true at most once per swing, and only
                    // after the wind-up delay has elapsed, so there is no
                    // instant contact damage.
                    if (!en.tryLandHit()) {
                        continue;
                    }
                    // The blow connects only when the player's body center lies
                    // inside the enemy's attack reach (body extended horizontally
                    // toward the player), so it can never damage the player from
                    // above/below where its weapon cannot reach.
                    Rectangle enemyReach = en.getAttackReachBox(player);
                    if (enemyReach != null && enemyReach.contains(pcx, pcy)) {
                        playerHealth--;
                        invincibilityTicks = INVINCIBILITY_DURATION;
                        if (playerHealth <= 0) {
                            setState(GameState.GAME_OVER);
                        }
                        break; // Only take one hit per tick.
                    }
                }
            }
        }
    }

    /*
     * Draws a filled heart shape centred at (cx, cy) with the given size.
     */
    private void drawHeart(Graphics2D g, int cx, int cy, int size, Color color) {
        g.setColor(color);
        int half = size / 2;
        int quarter = size / 4;
        // Two circles for the top bumps
        g.fillOval(cx - half, cy - quarter, half + 1, half + 1);
        g.fillOval(cx - 1, cy - quarter, half + 1, half + 1);
        // Triangle for the bottom point
        int[] xPts = {cx - half, cx + half, cx};
        int[] yPts = {cy, cy, cy + half};
        g.fillPolygon(xPts, yPts, 3);
    }

    /*
     * Draws the HUD overlay (hearts) in screen space, on top of the world.
     */
    private void drawHUD(Graphics2D g) {
        int heartSize = 22;
        int spacing = 8;
        int startX = 20;
        int startY = 25;

        for (int i = 0; i < MAX_HEALTH; i++) {
            int hx = startX + i * (heartSize + spacing);
            if (i < playerHealth) {
                drawHeart(g, hx + heartSize / 2, startY, heartSize, new Color(220, 40, 40));
            } else {
                drawHeart(g, hx + heartSize / 2, startY, heartSize, new Color(60, 60, 60));
            }
        }
    }

    // Entry point for all rendering. The super call clears the background, then we
    // branch on the current game state: the title screen draws the menu, otherwise
    // the normal world/sprites are painted.
    protected void paintComponent(Graphics g) {
        // This super call is required!
        super.paintComponent(g);

        if (state == GameState.TITLE) {
            paintTitle((Graphics2D) g);
            return;
        }

        // During the level-clear intermission the world is painted (frozen),
        // then the banner is layered on top in screen space.
        paintGame(g);
        if (state == GameState.LEVEL_CLEAR) {
            paintLevelClear((Graphics2D) g);
            return;
        }

        if (state == GameState.GAME_OVER) {
            paintGameOver((Graphics2D) g);
            return;
        }

        if (state == GameState.VICTORY) {
            paintVictory((Graphics2D) g);
            return;
        }

    }

    // Draws the in-game world: the camera-translated map, sprites, and the optional
    // hitbox debug overlay.
    private void paintGame(Graphics g) {
        // Work in screen space for the background clear, then switch to a camera-
        // translated context so all world content (map + sprites) pans together.
        Graphics2D world = (Graphics2D) g.create();
        world.translate((int) -camX, (int) -camY);

        // Paint the terrain/decor first (it sits behind the characters).
        if (map != null) {
            map.draw(world);
        }

        // Determine the player's invincibility flicker for this frame. While briefly
        // invincible after being hit, the player is drawn semi-transparent on alternating
        // few-tick cycles. We use an alpha composite (NOT a dark rectangle) so there is
        // no black box around the character, and the sprite is still "drawn" so its
        // animation keeps advancing.
        boolean playerFaint = player != null && invincibilityTicks > 0
                && (invincibilityTicks / 5) % 2 == 0;

        // Loop through sprites and call draw on each (in world coordinates).
        for (Sprite s : sprites) {
            if (playerFaint && s == player) {
                Composite old = world.getComposite();
                world.setComposite(
                        AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
                s.draw(world, s.getX(), s.getY(), getWidth(), getHeight());
                world.setComposite(old);
            } else {
                s.draw(world, s.getX(), s.getY(), getWidth(), getHeight());
            }
        }

        // Draw any arrows in flight, on top of the characters.
        for (Arrow a : arrows) {
            a.draw(world);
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

        // HUD in screen space (not affected by camera).
        drawHUD((Graphics2D) g);
    }

    /*
     * Entered when every enemy of the current wave is dead: show the
     * "Level Cleared" banner for a short intermission, then advance to the
     * next level whose wave has one more enemy.
     */
    private void levelCleared() {
        bannerTicks = BANNER_DURATION;
        setState(GameState.LEVEL_CLEAR);
    }

    /*
     * H key: skip the current level. All remaining enemies and arrows are
     * removed, and the run advances immediately: the level-clear banner runs
     * (or, on the final level, the game is won right away). While the banner
     * is already showing, H just ends the countdown so the next level loads
     * instantly.
     */
    private void skipLevel() {
        if (state == GameState.LEVEL_CLEAR) {
            bannerTicks = 0;
            return;
        }
        if (state != GameState.PLAYING) {
            return;
        }
        while (!enemies.isEmpty()) {
            Enemy en = enemies.remove(0);
            sprites.remove(en);
            deadEnemies.add(en);
        }
        arrows.clear();
        // Let the main timer resolve the advance: it detects the empty wave
        // and either shows the level-clear banner or ends the run with
        // VICTORY on the final level.
    }

    /*
     * Spawns the wave for the given level number. The wave size grows by one
     * enemy per level: level 1 -> 1, level 2 -> 2, level 3 -> 3, and so on.
     * Enemies are scattered on a loose grid of candidate anchor points and
     * each is snapped to the nearest walkable tile via map.findSpawn, so no
     * enemy starts inside water or a building.
     *
     * Composition: level 1 is a lone lancer; from level 2 on, Red Warriors
     * join and their count keeps growing (level 2: 1 of 2, level 4: 2 of 4);
     * from level 3 on, one Black Archer slot replaces the last lancer of the
     * wave (level 3: 1 of 3, level 4: 1 of 4), so each cleared level
     * introduces a measurably harder next wave.
     */
    private void spawnWave(int lvl) {
        if (enemyFactory == null) {
            return;
        }
        int count = lvl; // one more enemy than the previous level
        // From level 2 on, Red Warriors join the wave and their count keeps
        // growing (level 2: 1 of 2, level 4: 2 of 4).
        int redCount = lvl / 2;
        if (redCount > count) {
            redCount = count;
        }
        // From level 3 on, one slot of the remaining (non-Red) enemies is a
        // Black Archer (level 3: 1 of 2, level 4: 1 of 2).
        int archerCount = (lvl >= 3) ? 1 : 0;
        int lancerCount = count - redCount - archerCount;
        if (lancerCount < 0) {
            lancerCount = 0;
        }
        // Candidate anchor points ordered farthest-first from the player's spawn
        // (the top-left base). Level 1's lone enemy therefore starts on the far
        // side of the map instead of right next to the player, and any extra
        // enemies in later waves fill in from the next-farthest spots.
        int[] anchorX = {840, 840, 840, 480, 480, 120, 480, 120, 120};
        int[] anchorY = {600, 120, 360, 600, 120, 600, 360, 360, 120};
        for (int i = 0; i < count; i++) {
            int ax = anchorX[i % anchorX.length];
            int ay = anchorY[i % anchorY.length];
            int wx = (map != null) ? ax : 400;
            int wy = (map != null) ? ay : 300;
            int[] spot = (map != null)
                    ? map.findSpawn(wx, wy, enemyHeight, enemyHeight)
                    : new int[] {wx, wy};
            // Slot order: lancers first, then the Black Archer (if any),
            // then the Red Warriors.
            String type;
            if (i < lancerCount) {
                type = "lancer";
            } else if (i < lancerCount + archerCount) {
                type = "archer";
            } else {
                type = "warrior";
            }
            Enemy en = enemyFactory.create(spot[0], spot[1], type, lvl);
            allEnemies.add(en);
            enemies.add(en);
            sprites.add(en);
        }
        updateCamera();
    }

    /*
     * Draws the level-clear intermission overlay on top of the frozen world:
     * "Level N cleared" and the size of the incoming wave, so the player can
     * see the difficulty climbing.
     */
    private void paintLevelClear(Graphics2D g) {
        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Soft dark veil so the text stands out over the world.
        g.setColor(new Color(10, 10, 10, 140));
        g.fillRect(0, 0, w, h);

        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(30, w / 14)));
        FontMetrics fm = g.getFontMetrics();
        String msg = "Level " + level + " Cleared!";
        g.setColor(new Color(255, 214, 102));
        g.drawString(msg, cx - fm.stringWidth(msg) / 2, (int) (h * 0.42));

        g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(16, w / 34)));
        FontMetrics nf = g.getFontMetrics();
        int next = level + 1;
        String wave = "Next wave: " + next + (next == 1 ? " enemy" : " enemies");
        g.setColor(new Color(200, 210, 215));
        g.drawString(wave, cx - nf.stringWidth(wave) / 2, (int) (h * 0.52));
    }

    /*
     * Draws the victory overlay shown after the final (capped) level's wave is
     * cleared: "Victory!" and a restart prompt.
     */
    private void paintVictory(Graphics2D g) {
        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setColor(new Color(10, 10, 10, 200));
        g.fillRect(0, 0, w, h);

        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(32, w / 12)));
        FontMetrics fm = g.getFontMetrics();
        String msg = "Victory!";
        g.setColor(new Color(255, 214, 102));
        g.drawString(msg, cx - fm.stringWidth(msg) / 2, (int) (h * 0.40));

        g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(14, w / 40)));
        FontMetrics sf = g.getFontMetrics();
        String sub = "You cleared all " + MAX_LEVELS + " levels.";
        g.setColor(new Color(220, 230, 235));
        g.drawString(sub, cx - sf.stringWidth(sub) / 2, (int) (h * 0.47));

        g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(16, w / 38)));
        FontMetrics rf = g.getFontMetrics();
        String restart = "Press Enter or Space to play again";
        g.setColor(new Color(200, 210, 215));
        g.drawString(restart, cx - rf.stringWidth(restart) / 2, (int) (h * 0.58));
    }

    /*
     * Draws the game-over overlay: dark backdrop, "Game Over" text, and a
     * restart prompt.
     */
    private void paintGameOver(Graphics2D g) {
        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Dark semi-transparent backdrop over a dimmed scene.
        g.setColor(new Color(10, 10, 10, 200));
        g.fillRect(0, 0, w, h);

        // Game Over text
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(32, w / 12)));
        FontMetrics fm = g.getFontMetrics();
        String msg = "Game Over";
        g.setColor(new Color(220, 60, 60));
        g.drawString(msg, cx - fm.stringWidth(msg) / 2, (int) (h * 0.40));

        // Restart hint
        g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(16, w / 38)));
        FontMetrics rf = g.getFontMetrics();
        String restart = "Press Enter or Space to restart";
        g.setColor(new Color(200, 210, 215));
        g.drawString(restart, cx - rf.stringWidth(restart) / 2, (int) (h * 0.55));
    }

    /*
     * Draws the title screen: the game name, a short goal, the controls, and a
     * Start button. Everything is centred relative to the current panel size and
     * laid out proportionally so it stays readable if the window is resized. The
     * Start button's bounds are stored in startButton for click/hover hit-testing,
     * and it highlights when the mouse is over it. A gently blinking prompt hints
     * that Enter/Space also works as a keyboard start.
     */
    private void paintTitle(Graphics2D g) {
        int w = getWidth();
        int h = getHeight();
        int cx = w / 2;

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Dark backdrop so the bright text and button stand out clearly.
        g.setColor(new Color(15, 23, 30));
        g.fillRect(0, 0, w, h);

        // ---- Title (game name) ----
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(28, w / 18)));
        String title = GAME_NAME;
        FontMetrics tfm = g.getFontMetrics();
        int titleY = (int) (h * 0.24);
        // Soft drop shadow for a bit of depth.
        g.setColor(new Color(0, 0, 0, 160));
        g.drawString(title, cx - tfm.stringWidth(title) / 2 + 2, titleY + 2);
        g.setColor(new Color(255, 214, 102)); // warm gold
        g.drawString(title, cx - tfm.stringWidth(title) / 2, titleY);

        // ---- Goal ----
        g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(14, w / 42)));
        FontMetrics gf = g.getFontMetrics();
        String goal = "Goal: survive. Enemy lancers, Black Archers, and Red Warriors hunt you down - each wave is harder.";
        int goalY = (int) (h * 0.36);
        g.setColor(new Color(220, 230, 235));
        g.drawString(goal, cx - gf.stringWidth(goal) / 2, goalY);

        // ---- Controls ----
        g.setFont(new Font("Monospaced", Font.PLAIN, Math.max(13, w / 52)));
        FontMetrics cf = g.getFontMetrics();
        String[] controls = {
                "Controls:",
                "  Move   -  W A S D  /  Arrow Keys",
                "  Attack -  K",
                "  Swap   -  Q (warrior <-> archer)",
                "  Skip   -  H (skip to next level)",
        };
        int ctrlStartY = (int) (h * 0.46);
        int lineH = cf.getHeight() + 4;
        int widest = 0;
        for (String c : controls) {
            widest = Math.max(widest, cf.stringWidth(c));
        }
        int blockLeft = cx - widest / 2;
        g.setColor(new Color(180, 200, 210));
        for (int i = 0; i < controls.length; i++) {
            if (i == 0) {
                // Header centred
                g.drawString(controls[i], cx - cf.stringWidth(controls[i]) / 2,
                        ctrlStartY + i * lineH);
            } else {
                g.drawString(controls[i], blockLeft, ctrlStartY + i * lineH);
            }
        }

        // ---- Start button ----
        g.setFont(new Font("SansSerif", Font.BOLD, Math.max(18, w / 34)));
        FontMetrics bf = g.getFontMetrics();
        String label = "Start Game";
        int bw = bf.stringWidth(label) + 60;
        int bh = bf.getHeight() + 28;
        int bx = cx - bw / 2;
        int by = (int) (h * 0.70);
        startButton.setBounds(bx, by, bw, bh);

        boolean hover = startButton.contains(mousePos);
        // Rounded button with a fill that lightens on hover, plus a border.
        g.setColor(hover ? new Color(96, 168, 90) : new Color(60, 132, 64));
        g.fillRoundRect(bx, by, bw, bh, 18, 18);
        g.setColor(hover ? new Color(190, 245, 185) : new Color(120, 200, 120));
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(bx, by, bw, bh, 18, 18);
        g.setColor(Color.WHITE);
        g.drawString(label, cx - bf.stringWidth(label) / 2,
                by + (bh + bf.getAscent() - bf.getDescent()) / 2);

        // ---- Blinking hint ----
        boolean show = (System.currentTimeMillis() / 600) % 2 == 0;
        if (show) {
            g.setFont(new Font("SansSerif", Font.ITALIC, Math.max(12, w / 50)));
            FontMetrics hf = g.getFontMetrics();
            String hint = "Press Enter or click Start";
            g.setColor(new Color(200, 210, 215));
            g.drawString(hint, cx - hf.stringWidth(hint) / 2, by + bh + 34);
        }
    }

}
