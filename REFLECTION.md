I pick the game map generation and wall collision logic as my prompt. Unline designing a map myself, I gathered images such as house and grass, then used gwen to generate a game map.



Prompt: game works. When we approach walls from the top, the character stays one tile above than it should be. Fix the collision issue. Make no mistakes.






Prompt: Game works. Now, create game map. Put walls here and there.
Put walls here and there. However, the wall collision logic was still off.

Prompt: Put less walls. Also, change game map every level if you dont already change

Prompt: There is something wrong with the  collision logic. When you approach a wall form top, it works. However, when you approach from other dirctions, it stops you earlier. Why is that and fix it.

It worked after this prompt. The AI changed GameMap.java. It had a collision box that was inset to match the character's feet. Thats why approaching from the top worked. The AI then measured pixel bounds of our character and adjusted BOX_INSET_TOP and BOX_INSET_X in isBodyBlocked function so all four edges aligned with the character body.
Here is the code:
public boolean isBodyBlocked(double spriteX, double spriteY, double w, double h) {
        double left = spriteX + Math.max(1.0, w * BOX_INSET_X);
        double right = spriteX + w - Math.max(1.0, w * BOX_INSET_X);
        double top = spriteY + Math.max(1.0, h * BOX_INSET_TOP);
        double bottom = spriteY + h - Math.max(1.0, h * BOX_INSET_BOTTOM); // the visible feet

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