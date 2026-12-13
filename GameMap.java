import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

/**
 * GameMap class
 * A tile-based game world. It loads a tile sheet (grass / water) plus decorative
 * sprite-sheet assets (trees, rocks, bushes) and building images, lays them out
 * on a fixed grid, and renders everything in world coordinates. The map also owns
 * a boolean collision grid derived from water tiles and solid object footprints, so
 * the player controller and enemies can query whether a world point is walkable.
 *
 * Rendering is intentionally camera-agnostic: the caller (GamePanel) translates the
 * Graphics context by the camera offset, and the map simply paints tiles and decor at
 * their absolute world positions. Decor is drawn back-to-front (sorted by base Y) so
 * taller objects overlap correctly with the characters standing behind them.
 *
 * @author Purdue CS
 * @version December 3, 2026
 */
class GameMap {

    // Pixel size of a single map tile (matches the Tiny Swords tileset cell size).
    static final int TILE = 48;

    // Number of tile columns / rows in the world grid.
    private final int cols;
    private final int rows;

    // Tileset slices used for the ground layer.
    private final BufferedImage grassTile;
    private final BufferedImage waterTile;
    // Tileable background painted under everything (covers any gaps / water).
    private final BufferedImage waterBg;

    // Decorative sprite-sheet frames (first frame of each strip) and buildings.
    private final BufferedImage tree;
    private final BufferedImage rock;
    private final BufferedImage rock2;
    private final BufferedImage bush;
    private final BufferedImage castle;
    private final BufferedImage tower;
    private final BufferedImage house;

    // Per-tile walkability: true = blocked (water or solid object footprint).
    private final boolean[][] blocked;

    // A placed decoration with its anchor (bottom-center) in world pixels and the
    // single footprint tile it blocks.
    private static final class Deco {
        final BufferedImage img;
        final int anchorX;   // world x of the object's horizontal center
        final int baseY;     // world y of the object's bottom edge (its "ground" line)

        Deco(BufferedImage img, int anchorX, int baseY) {
            this.img = img;
            this.anchorX = anchorX;
            this.baseY = baseY;
        }
    }

    private final ArrayList<Deco> decor = new ArrayList<>();

    // Target render heights (in pixels) for each decor type. Images are scaled
    // uniformly to this height so they don't extend above the world boundary.
    private static final int TREE_HEIGHT = 120;
    private static final int ROCK_HEIGHT = 48;
    // Slightly taller: used for the "wall" rock segments so they read as solid
    // barriers rather than loose boulders.
    private static final int WALL_ROCK_HEIGHT = 64;
    private static final int BUSH_HEIGHT = 40;
    private static final int CASTLE_HEIGHT = 160;
    private static final int TOWER_HEIGHT = 140;
    private static final int HOUSE_HEIGHT = 110;

    /**
     * Reads a PNG and returns it, printing a stack trace and returning a blank
     * placeholder if the file is missing (keeps the game runnable during development).
     */
    private static BufferedImage load(String path) {
        try {
            BufferedImage img = ImageIO.read(new File(path));
            if (img != null) {
                return img;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        System.err.println("GameMap: could not load image '" + path + "'");
        return new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
    }

    /**
     * Builds the game map: loads assets, slices the tileset, lays out the world,
     * and computes the collision grid.
     *
     * @param cols Number of tile columns.
     * @param rows Number of tile rows.
     */
    public GameMap(int cols, int rows) {
        this.cols = cols;
        this.rows = rows;
        this.blocked = new boolean[rows][cols];

        BufferedImage tileset = load("Tilemap_color1.png");
        // The Tiny Swords tile sheet is a grid of 48x48 cells. Pull known-good cells:
        // grass from near the top-left and water from the blue region at the bottom.
        this.grassTile = slice(tileset, 1, 0);
        this.waterTile = slice(tileset, 8, 7);
        this.waterBg = load("Water_Background.png");

        // Decor sprite sheets are horizontal strips; use the first (idle) frame,
        // then scale every image to a fixed render height. Without this scaling,
        // large source images (e.g. the 256px tree frame) placed near the top of
        // the map draw above y=0 and get clipped ("cut-off" trees).
        this.tree = scaleToHeight(firstFrame(load("Tree1.png")), TREE_HEIGHT);
        this.rock = scaleToHeight(load("Rock1.png"), ROCK_HEIGHT);
        this.rock2 = scaleToHeight(load("Rock2.png"), WALL_ROCK_HEIGHT);
        this.bush = scaleToHeight(firstFrame(load("Bush1.png")), BUSH_HEIGHT);
        this.castle = scaleToHeight(load("Castle.png"), CASTLE_HEIGHT);
        this.tower = scaleToHeight(load("Tower.png"), TOWER_HEIGHT);
        this.house = scaleToHeight(load("House1.png"), HOUSE_HEIGHT);

        buildLayout(1);
    }

    /**
     * Rebuilds this map's collision grid and decorations in place for a given
     * level variant. Callers (the panel) hold references to this very GameMap
     * object (every Enemy closes over it), so regenerating in place -- rather than
     * constructing a fresh map -- keeps all existing collision checks valid.
     *
     * <p>The upper-left base (castle, its short wall, and the spawn lane) is
     * constant across variants so the player's spawn point is always walkable;
     * only the field obstacles (rocks / trees / bushes) change, giving each level
     * a distinct map.
     *
     * @param variant 1-based level number selecting which field layout to use.
     */
    public void regenerate(int variant) {
        buildLayout(variant);
    }

    // Extract a single TILE x TILE cell from the tileset at grid (col,row).
    private static BufferedImage slice(BufferedImage sheet, int col, int row) {
        int cw = Math.min(TILE, sheet.getWidth() - col * TILE);
        int ch = Math.min(TILE, sheet.getHeight() - row * TILE);
        return sheet.getSubimage(col * TILE, row * TILE, Math.max(1, cw), Math.max(1, ch));
    }

    // Return the first square frame of a horizontal sprite strip.
    private static BufferedImage firstFrame(BufferedImage strip) {
        int h = strip.getHeight();
        int w = Math.min(h, strip.getWidth());
        return strip.getSubimage(0, 0, w, h);
    }

    // Scale an image uniformly so its height equals targetHeight (width adjusts
    // proportionally). Uses nearest-neighbour to keep the pixel-art style crisp.
    private static BufferedImage scaleToHeight(BufferedImage src, int targetHeight) {
        if (src == null || src.getHeight() == targetHeight) {
            return src;
        }
        int targetWidth = Math.max(1, (int) Math.round(
                (double) src.getWidth() * targetHeight / src.getHeight()));
        BufferedImage out = new BufferedImage(targetWidth, targetHeight,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(src, 0, 0, targetWidth, targetHeight, null);
        g.dispose();
        return out;
    }

    /**
     * Author the world for a given level variant. A grassy field is bordered by
     * water (so the player cannot walk off the edge). The player's base is a castle
     * in the upper-left guarded by a short rock wall; the rest of the map is kept
     * deliberately open with only a handful of rocks, trees and bushes so there is
     * always a clear walking route between the base and every enemy spawn anchor.
     *
     * <p>Because {@link #regenerate(int)} can be called again mid-run (once per
     * level), the base region is identical for every variant -- which keeps the
     * player's spawn point (around tile (3,6)) walkable no matter what -- and only
     * the field obstacles vary, so each level presents a new map.
     *
     * @param variant 1-based level number selecting which field layout to use.
     */
    private void buildLayout(int variant) {
        // Start clean: drop any decorations from a previous variant and open the
        // whole grid before laying the current one down.
        decor.clear();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                blocked[r][c] = false;
            }
        }

        // Water border (one tile thick all the way around).
        for (int c = 0; c < cols; c++) {
            blocked[0][c] = true;
            blocked[rows - 1][c] = true;
        }
        for (int r = 0; r < rows; r++) {
            blocked[r][0] = true;
            blocked[r][cols - 1] = true;
        }

        // --- Constant base (upper-left), shared by every level ---
        // The castle anchors the corner (its base sits on tile (3,2); the image
        // overhangs upward, so only that one tile blocks).
        placeBuilding(castle, 3, 2);
        // A short two-rock wall in front of the castle, leaving an open lane down
        // column 4 so the base is never a dead end.
        scatter(rock2, new int[][]{{5, 3}, {6, 3}});

        // --- Field obstacles, one sparse arrangement per level variant ---
        int v = variant % 4;
        if (v == 1) {
            scatter(rock, new int[][]{{12, 6}, {13, 7}});
            scatter(tree, new int[][]{{8, 4}, {16, 5}, {6, 10}});
            scatter(bush, new int[][]{{14, 9}});
        } else if (v == 2) {
            scatter(rock, new int[][]{{9, 8}, {10, 9}});
            scatter(tree, new int[][]{{15, 4}, {5, 11}, {17, 8}});
            scatter(bush, new int[][]{{12, 5}});
        } else if (v == 3) {
            scatter(rock, new int[][]{{7, 6}, {14, 11}});
            scatter(tree, new int[][]{{11, 4}, {16, 6}, {4, 9}});
            scatter(bush, new int[][]{{9, 12}});
        } else {
            scatter(rock, new int[][]{{13, 5}, {8, 10}});
            scatter(tree, new int[][]{{17, 4}, {5, 7}, {15, 10}});
            scatter(bush, new int[][]{{11, 8}, {6, 12}});
        }
    }

    /**
     * Spiral out from (startRow, startCol) and return the nearest tile that is
     * strictly inside the water border and not blocked. The border tiles are
     * always treated as off-limits so callers never receive a route that runs
     * along the map edge.
     *
     * @param startRow Row to spiral out from.
     * @param startCol Column to spiral out from.
     * @return int[]{row, col} of the nearest walkable tile, or the start tile
     *         itself if none was found (defensive fallback).
     */
    public int[] nearestOpen(int startRow, int startCol) {
        for (int radius = 0; radius < Math.max(cols, rows); radius++) {
            for (int dr = -radius; dr <= radius; dr++) {
                for (int dc = -radius; dc <= radius; dc++) {
                    if (Math.max(Math.abs(dr), Math.abs(dc)) != radius) {
                        continue;
                    }
                    int r = startRow + dr;
                    int c = startCol + dc;
                    if (r <= 0 || r >= rows - 1 || c <= 0 || c >= cols - 1) {
                        continue;
                    }
                    if (!blocked[r][c]) {
                        return new int[]{r, c};
                    }
                }
            }
        }
        return new int[]{startRow, startCol};
    }

    // Mark tiles inside an axis-aligned ellipse as blocked/unblocked.
    private void fillEllipse(int cx, int cy, int rx, int ry, boolean val) {
        for (int r = cy - ry; r <= cy + ry; r++) {
            for (int c = cx - rx; c <= cx + rx; c++) {
                if (c <= 0 || c >= cols - 1 || r <= 0 || r >= rows - 1) {
                    continue; // never touch the water border
                }
                double dx = (double) (c - cx) / rx;
                double dy = (double) (r - cy) / ry;
                if (dx * dx + dy * dy <= 1.0) {
                    blocked[r][c] = val;
                }
            }
        }
    }

    // Place a building image whose base sits on tile (col,row); block just that tile.
    private void placeBuilding(BufferedImage img, int col, int row) {
        decor.add(new Deco(img, col * TILE + TILE / 2, (row + 1) * TILE));
        markBlocked(new int[]{col}, new int[]{row});
    }

    // Place single-tile decorations (trees/rocks/bushes) at the given tile coords,
    // skipping any that land on already-blocked tiles.
    private void scatter(BufferedImage img, int[][] cells) {
        for (int[] cell : cells) {
            int col = cell[0];
            int row = cell[1];
            if (col <= 0 || col >= cols - 1 || row <= 0 || row >= rows - 1) {
                continue;
            }
            if (blocked[row][col]) {
                continue;
            }
            decor.add(new Deco(img, col * TILE + TILE / 2, (row + 1) * TILE));
            blocked[row][col] = true;
        }
    }

    // Mark a set of (col,row) pairs as blocked.
    private void markBlocked(int[] bCols, int[] bRows) {
        for (int r : bRows) {
            for (int c : bCols) {
                if (c >= 0 && c < cols && r >= 0 && r < rows) {
                    blocked[r][c] = true;
                }
            }
        }
    }

    /**
     * @return The number of tile columns in the world.
     */
    public int getTileCols() {
        return cols;
    }

    /**
     * @return The number of tile rows in the world.
     */
    public int getTileRows() {
        return rows;
    }

    /**
     * True if the given tile is blocked (non-walkable). Out-of-bounds tiles are
     * treated as blocked.
     *
     * @param row Tile row.
     * @param col Tile column.
     * @return Whether that tile blocks movement.
     */
    public boolean isTileBlocked(int row, int col) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            return true;
        }
        return blocked[row][col];
    }

    /**
     * @return True if a world point lies on a blocked (non-walkable) tile or outside
     *         the map bounds.
     */
    public boolean isBlocked(double worldX, double worldY) {
        int col = (int) Math.floor(worldX / TILE);
        int row = (int) Math.floor(worldY / TILE);
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            return true;
        }
        return blocked[row][col];
    }

    // Default insets (fractions of the sprite size) used when building a
    // sprite's collision box. Every edge of the box must line up with the
    // VISIBLE body of the art, otherwise the character stops at a different
    // distance from the wall depending on which direction it approaches from.
    //
    // NOTE: the player and enemies no longer use these constants -- each sprite
    // measures its own opaque art via AnimatedSprite.getCollisionInsets() and
    // passes per-sprite values to the isBodyBlocked overload. These defaults
    // only remain for findSpawn(), which positions spawns from a raw height
    // without a live sprite to measure.
    //
    // The Tiny Swords frames carry transparent bands around the body. Measuring
    // the opaque pixels of every frame used in-game (Warrior/Archer/RedWarrior
    // at 96px: top ~24-26%, bottom ~29%, sides ~28-30%) gives the values below.
    //
    // Each inset therefore corresponds to one approach direction:
    // IMPORTANT: a LARGER inset shrinks the box and lets the character get
    // CLOSER to the wall before being stopped; a smaller inset does the
    // opposite.
    //
    //  - BOX_INSET_BOTTOM (0.29) -> the visible feet line. A character moving
    //    DOWN into a wall ("approaching from the top") is stopped exactly at
    //    the wall's base. This is the reference feel.
    //  - BOX_INSET_TOP (0.27) -> slightly inside the visible head margin
    //    (~0.24-0.26). A character moving UP into a wall ("approaching from
    //    the bottom") gets a bit closer to the wall than the top-down
    //    reference. The head is narrow, so the few pixels of visible overlap
    //    are not noticeable.
    //  - BOX_INSET_X (0.30) -> slightly inside the visible body-side margins
    //    (~0.27-0.32). Horizontal approaches (left or right into a wall) let
    //    the character hug the wall tighter than the top-down reference; the
    //    overlap is at most a few pixels on the shoulders.
    private static final double BOX_INSET_X = 0.30;
    private static final double BOX_INSET_TOP = 0.27;
    private static final double BOX_INSET_BOTTOM = 0.29;

    /**
     * True if a sprite of the given size, positioned with its top-left at
     * (spriteX, spriteY), has any part of its body overlapping a blocked tile.
     *
     * <p>Collision tests the sprite's body box (inset top AND bottom to match the
     * visible head/feet of the art) against every tile it overlaps. This keeps
     * walls solid from all four directions while resting the character's feet
     * exactly at a wall's base: a character approaching from below is stopped by
     * the box top, and one approaching from the top (moving down) is stopped by
     * the box bottom, which now aligns with the visible feet instead of the
     * transparent frame margin.
     *
     * @param spriteX Sprite top-left x in world pixels.
     * @param spriteY Sprite top-left y in world pixels.
     * @param w       Sprite width in pixels.
     * @param h       Sprite height in pixels.
     * @return True if the sprite's body box overlaps any blocked tile (or the
     *         box extends outside the map bounds).
     */
    public boolean isBodyBlocked(double spriteX, double spriteY, double w, double h) {
        return isBodyBlocked(spriteX, spriteY, w, h,
                BOX_INSET_X, BOX_INSET_TOP, BOX_INSET_X, BOX_INSET_BOTTOM);
    }

    /**
     * Sprite-specific overload: the collision box is inset by the caller's own
     * art measurements ({@link AnimatedSprite#getCollisionInsets()}), so each
     * character's box hugs its visible body instead of assuming every sprite
     * shares the warrior-style framing.
     *
     * @param insetLeft   Fraction of the width trimmed off the box's left edge.
     * @param insetTop    Fraction of the height trimmed off the box's top edge.
     * @param insetRight  Fraction of the width trimmed off the box's right edge.
     * @param insetBottom Fraction of the height trimmed off the box's bottom edge.
     */
    public boolean isBodyBlocked(double spriteX, double spriteY, double w, double h,
                                  double insetLeft, double insetTop,
                                  double insetRight, double insetBottom) {
        double left = spriteX + Math.max(1.0, w * insetLeft);
        double right = spriteX + w - Math.max(1.0, w * insetRight);
        double top = spriteY + Math.max(1.0, h * insetTop);
        double bottom = spriteY + h - Math.max(1.0, h * insetBottom); // the visible feet

        // Scan every tile the box touches. The tiny epsilon keeps a box that
        // merely touches a tile edge (0px overlap) from counting against that tile.
        int c0 = (int) Math.floor(left / TILE);
        int c1 = (int) Math.floor((right - 0.001) / TILE);
        int r0 = (int) Math.floor(top / TILE);
        int r1 = (int) Math.floor((bottom - 0.001) / TILE);
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                if (c < 0 || c >= cols || r < 0 || r >= rows || blocked[r][c]) {
                    return true;
                }
            }
        }
        return false;
    }

    // Total world width / height in pixels (used by the camera for clamping).
    public int getWorldWidth() {
        return cols * TILE;
    }

    public int getWorldHeight() {
        return rows * TILE;
    }

    /**
     * Find a guaranteed walkable spawn position near the requested world point. If the
     * requested feet tile is blocked, this spirals outward until an open tile is found
     * and returns the matching top-left sprite coordinate for the given size.
     *
     * @param desiredX Desired world x (sprite top-left).
     * @param desiredY Desired world y (sprite top-left).
     * @param w        Sprite width in pixels.
     * @param h        Sprite height in pixels.
     * @return An int[]{x, y} top-left position whose feet land on open grass.
     */
    public int[] findSpawn(int desiredX, int desiredY, int w, int h) {
        // Match the body-box feet convention used by isBodyBlocked: the visible feet
        // sit at the box bottom (spriteY + h - bottomInset), horizontally centred.
        double feetY = desiredY + h - Math.max(1.0, h * BOX_INSET_BOTTOM);
        int footCol = (int) Math.floor((desiredX + w / 2.0) / TILE);
        int footRow = (int) Math.floor(feetY / TILE);
        for (int radius = 0; radius < Math.max(cols, rows); radius++) {
            for (int dr = -radius; dr <= radius; dr++) {
                for (int dc = -radius; dc <= radius; dc++) {
                    if (Math.max(Math.abs(dc), Math.abs(dr)) != radius) {
                        continue; // only the ring at this radius
                    }
                    int r = footRow + dr;
                    int c = footCol + dc;
                    if (c <= 0 || c >= cols - 1 || r <= 0 || r >= rows - 1) {
                        continue;
                    }
                    if (!blocked[r][c]) {
                        int x = c * TILE + (TILE - w) / 2;
                        // Rest the visible feet at the base of the standing tile r,
                        // keeping the box bottom just inside tile r (1px above its base)
                        // so it never pokes into the tile below and read as blocked.
                        double feetFromTop = h - Math.max(1.0, h * BOX_INSET_BOTTOM);
                        int y = (int) Math.floor((r + 1) * TILE - 1 - feetFromTop);
                        return new int[]{Math.max(TILE, x), Math.max(TILE, y)};
                    }
                }
            }
        }
        return new int[]{desiredX, desiredY}; // fallback: unchanged
    }

    /**
     * Paint the world (ground tiles then Y-sorted decorations). The caller is expected
     * to have already translated the graphics context by the camera offset.
     *
     * @param g The graphics context in world coordinates.
     */
    public void draw(Graphics2D g) {
        // Water background fills the whole world so the lake/pond get the tileable
        // pattern rather than a flat slice.
        TexturePaint bg = new TexturePaint(waterBg,
                new Rectangle(0, 0, waterBg.getWidth(), waterBg.getHeight()));
        g.setPaint(bg);
        g.fillRect(0, 0, getWorldWidth(), getWorldHeight());

        // Ground tiles: grass where walkable, water where blocked.
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                BufferedImage t = blocked[r][c] ? waterTile : grassTile;
                g.drawImage(t, c * TILE, r * TILE, null);
            }
        }

        // Decorations, drawn back-to-front by base Y for correct depth overlap.
        ArrayList<Deco> sorted = new ArrayList<>(decor);
        sorted.sort((a, b) -> Integer.compare(a.baseY, b.baseY));
        for (Deco d : sorted) {
            int dx = d.anchorX - d.img.getWidth() / 2;
            int dy = d.baseY - d.img.getHeight();
            g.drawImage(d.img, dx, dy, null);
        }
    }
}
