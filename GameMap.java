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
        this.bush = scaleToHeight(firstFrame(load("Bush1.png")), BUSH_HEIGHT);
        this.castle = scaleToHeight(load("Castle.png"), CASTLE_HEIGHT);
        this.tower = scaleToHeight(load("Tower.png"), TOWER_HEIGHT);
        this.house = scaleToHeight(load("House1.png"), HOUSE_HEIGHT);

        buildLayout();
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
     * Author the world: a grassy field bordered by water (so the player cannot walk
     * off the edge) with a lake in the lower-right and a small pond. Buildings and
     * natural decorations are then placed only on open grass, each blocking a single
     * base tile. The layout is kept deliberately sparse so there is always a clear
     * walking route between the spawn areas and the lake-free upper-left.
     */
    private void buildLayout() {
        // 1. Solid grass base (everything walkable).
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                blocked[r][c] = false;
            }
        }

        // 2. Water border (one tile thick all the way around).
        for (int c = 0; c < cols; c++) {
            blocked[0][c] = true;
            blocked[rows - 1][c] = true;
        }
        for (int r = 0; r < rows; r++) {
            blocked[r][0] = true;
            blocked[r][cols - 1] = true;
        }

        // 3. A rounded lake in the lower-right quadrant, kept away from the edges so
        //    a grass ring still lets characters walk around it.
        fillEllipse(cols - 9, rows - 7, 6, 4, true);

        // 4. A small pond near the center for visual interest.
        fillEllipse(12, 9, 2, 1, true);

        // 5. Buildings in the upper-left "base". Each blocks only its base tile.
        placeBuilding(castle, 3, 3);
        placeBuilding(tower, 5, 3);
        placeBuilding(house, 3, 5);

        // 6. Natural decorations scattered over walkable grass only.
        scatter(tree, new int[][]{{8, 2}, {10, 5}, {15, 3}, {6, 8}, {9, 11}, {16, 6}, {18, 4}});
        scatter(rock, new int[][]{{11, 7}, {14, 5}, {7, 6}, {13, 12}});
        scatter(bush, new int[][]{{6, 5}, {9, 8}, {12, 6}, {5, 9}, {10, 13}, {15, 9}, {8, 11}});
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

    /**
     * True if a sprite of the given size, positioned with its top-left at
     * (spriteX, spriteY), has any part of its "feet" resting on a blocked tile.
     *
     * <p>Earlier collision checks sampled only a single point (the horizontal centre
     * at 85% of the sprite height). That let the body of a character slide onto a wall
     * tile from the side while the lone centre stayed on open grass, so a player or
     * enemy could appear to stand "on top of" a wall when approaching from the side.
     * This keeps the SAME foot row (85% height) so vertical behaviour is unchanged, but
     * samples it across the sprite's width (left inset, centre, right inset) so any
     * horizontal overlap with a solid tile blocks the move. The width inset keeps the
     * hitbox roughly the size of the visible feet rather than the full art box.
     *
     * @param spriteX Sprite top-left x in world pixels.
     * @param spriteY Sprite top-left y in world pixels.
     * @param w       Sprite width in pixels.
     * @param h       Sprite height in pixels.
     * @return True if any sampled foot point lies on a blocked tile.
     */
    public boolean isFeetBlocked(double spriteX, double spriteY, double w, double h) {
        // Single foot row at 85% height, identical to the historical convention so the
        // blocked region does not shift vertically. Only the horizontal sampling widens.
        double inset = Math.max(1.0, w * 0.18);
        double footY = spriteY + h * 0.85;
        double left = spriteX + inset;
        double centerX = spriteX + w / 2.0;
        double right = spriteX + w - inset;

        return isBlocked(left, footY)
                || isBlocked(centerX, footY)
                || isBlocked(right, footY);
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
        // Match GamePanel's feet convention: collision point is the horizontal center
        // at 85% of the sprite height.
        int footCol = (int) Math.floor((desiredX + w / 2.0) / TILE);
        int footRow = (int) Math.floor((desiredY + h * 0.85) / TILE);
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
                        int y = r * TILE + TILE - h - 2;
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
