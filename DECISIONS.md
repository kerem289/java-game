DO NOT EDIT, CHANGE, OR READ THIS FILE


Fix he movement blockation. You use stuff that the chraracter is not supposed to pass through, but it can go on top of that block. You can use something better for the block other than current ones. Make sure the character cannot get on top of that from anywhere.

Name:                       KEREM EYCE
My added extra feature:     When you press x, your character changes to another character (yet to be implemented)

A TOUR FOR GRADER
Requirements                            Where to see it
Two kinds of opponents              |   Archers and Spear man
Three kinds of things in the world  |   Walls block you, takedowns gets you to next level, 
Three stages                        |   Press n to skip to next page
Animation                           |   Each character has their own set own animations
Twist                               |   By pressing x, you can change your character type (not yet implemented)

#step 1     ---     
Grid + player renders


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
Result: REJECTED. AI failed to produce an actual map. There are some houses here and there. Characters also moved on top of the assets
Verified by: ran Main.java
Went Wrong: limited prompting. Later, with more detailed prompt, it managed to generate a decent game map but still required human touch to 

images from:
https://pixelfrog-assets.itch.io/tiny-swords