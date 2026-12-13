Name:                       KEREM EYCE
My added extra feature:     When you press q, your character switches between the warrior and the archer (intermittent change, while the game continues)


# Oracle Verification Plan (adapted to my project)

| # | Step | Oracle |
|---|------|--------|
| 1 | Tile map + player sprite renders | eyes |
| 2 | WASD / arrow-key movement (camera follows) | eyes (focus trap lives here) |
| 3 | Collision walls and buildings block the player | test / run |
| 4 | Lancer chases + player can be killed | eyes + run |
| 5 | Victory after final wave + restart with Enter | run |
| 6 | Second kind of enemy where a an Archer shoots arrows | test + eyes |
| 7 | Title screen + level-cleared / wave status banners | eyes |
| 8 | Levels 2 and 3, waves scale, and new enemies join | test / run |
| 9 | Attack animation + arrow flight and hit effects | eyes |
| 10 | Twist, part 1: press Q to swap warrior -> archer | eyes + run |
| 11 | Twist, part 2: press Q again to swap back, mid-game, keeping position and momentum | eyes + run |

A TOUR FOR GRADER
Requirements                            Where to see it
Three kinds of opponents            |   Archer, Lancer, and Warrior
Three kinds of things in the world  |   Walls block you, takedowns gets you to next level, k to attack enemy
Three stages                        |   Press h to skip to next page
Animation                           |   Each character has their own set own animations
Twist                               |   By pressing q, you can switch your character between warrior and archer mid-game


### Entry 1 - step "initialize character"
prompt: I have a simple playable game in main.java and other folders. I downloaded a sprite sheet called as tiny swords. There I want you to use 1 of the characters there instead of the characters coded inside current code (the characters dont exist)
Result: ACCEPTED. It changed the codebase so that the new character is visible and animated
Verified by: Reviewing the code changes and running main java file
Went wrong: nothing

### Entry 2 - step "character resizing, enemies, path manipulation"
Prompt: 1) Make the characters slightly smaller, 2) make enemies. animeate them Add attack pattern, 3) move the png files you use to the base folder
Result: REJECTED. It made the animation laggy. The added characters swung their sword too early. Resizing logic made it slower and momentarily stopped main drawing animation
Verified by: Ran Main.java and observed characters
Went Wrong: Qwen capability overestimation. Sent prompts more detailed and one by one
(additional, wanted to add) Observation: I have seen that AI struggles when multiple tasks given to it at once. In example, I gave it 3 different tasks and it took Qwen a lot of time to fix the errors and bugs. In the end, it was still unplayable

### Entry 3 - step "character resizing, enemies, path manipulation"
Prompt: Review the code. Then, introduce a game map. You can use assets that are present in current folders.
Result: ACCEPTED. AI didn't 100% to produce a good map. There were some houses here and there. Characters also moved on top of the assets. Later fixed by prompting again.
Verified by: ran Main.java
Went Wrong: limited prompting. Later, with more detailed prompt, it managed to generate a decent game map but still required human touch to isFeetBlocked function to use multiple character points for blocking logic

### Entry 4 - my feature
Prompt: game works. I want to implement a new feature. When I press q, I want my character to switch with some other character. When we press q again, I want to switch to current character. This should happen while the game is continuing. You can find different characters from Tiny Swords folder. Move the location of the character you choose to the current folder.
Result: ACCEPTED, AI implemented basics of character switching but still needed improvement
Verified by: running Main.java and pressing q
Went Wrong: There were two characters at a time instead of 1. It didnt change characters transmittently. Had to prompt again for that again.

## Entry 5 - archer attack animation
Prompt: Game works. Fix archer animation. When the arcer uses arrow,  I want the arrow to travel for some distance and then disappear. Make no mistakes
Result: ACCEPTED, AI successfully changed archer animation just as I wanted it to be
Verified by: running main, switching to archer, and using attack feature
Went Wrong: Archer attack hitbox is bigger than I wanted it to be. Asked Qwen to decrease it later.

## Entry 6 - Adding enemies
Prompt: Game works. Just like current enemies, I want you to add one last enemy to the game. Move the enemy images into the base folder and animate it accordingly.
Result: REJECTED, AI added the same enemy type but in a different color
Verified by: running Main.java and playing
Went Wrong: AI didn't understand that I wanted a new unique enemy

## Entry 7 - Adding sountrack
Prompt: I have menu.mp3 and game.mp3 Make sure that menu.mp3 plays in the menu screen and game.mp3 plays while the game is playing. Play only one sound at a time.
Result: ACCEPTED, successfully implemented sountrack system
Verified by: running game and listening
Went Wrong: nothing

images from:
https://pixelfrog-assets.itch.io/tiny-swords