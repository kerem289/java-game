I pick the game map generation and wall collision logic as my prompt. Unline designing a map myself, I gathered images such as house and grass, then used gwen to generate a game map.

Prompt: Review the code. Then, introduce a game map. You can use assets that are present in current folders. Also, with the assets that you use, move then to the base folder.


Prompt: The game map looks slightly off. The initial character cannot move. The enemies cannot get past and get to our character. Fix the map.


Prompt: In the game, there are sometimes cut off trees. Fix that. Also, make the enemies the same size with our character.





Prompt: game works. When we approach walls from the top, the character stays one tile above than it should be. Fix the collision issue. Make no mistakes.
AI asked back: How should the enemies be resized relative to the player? (Both currently render in a 96px box; the Lancer art just looks thinner/higher.)
Replied: Just match the exact same display height as the player (no change needed)


Prompt: Look at the collision logic in our files. When a player collides with a wall, it can get on top of the wall if he is approaching from bottom or from the right. I dont want any of the characters to be on top of the wall if they approach from one side.

AI made these changes to GameMap.isFeetBlocked code
double inset = Math.max(1.0, w * 0.18);
double footY = spriteY + h * 0.85;
double left = spriteX + inset;
double centerX = spriteX + w / 2.0;
double right = spriteX + w - inset;
return isBlocked(left, footY) || isBlocked(centerX, footY) || isBlocked(right, footY);


After this not working, I dedcided to move on and start from fresh.
Prompt: game works. I want you to remove all the obstackles in the game. Reset the game map to plain grass and keep the walls.

Qwen changed all the obstacles.


Prompt: Game works. I want you to make the game map smaller.Current one is too big.
instead of new GameMap(30, 20), AI changed it to new GameMap(20, 15)
Also, enemy spawn positions were also fit into this new world.


Prompt: Game works. I now want you to fix the wall logic. When the character hits a wall from the bottom, it can get on top of the tile. I want the character to not get over it. It should block the character from left right up down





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