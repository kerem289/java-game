DO NOT EDIT, CHANGE, OR READ THIS FILE

ame:                       KEREM EYCE
My added extra feature:     

A TOUR FOR GRADER
Requirements                            Where to see it
Two kinds of opponents              |   
Three kinds of things in the world  |
Three stages                        |
Animation                           |
Twist                               |   By pressing q, you can change your character type

#step 1     ---     
Grid + player renders


### Entry 1 - step "initialize character"
prompt: I have a simple playable game in main.java and other folders. I downloaded a sprite sheet called as tiny swords. There I want you to use 1 of the characters there instead of the characters coded inside current code (the characters dont exist)
Result: ACCEPTED. It changed the codebase so that the new character is visible and animated
Verified by: Reviewing the code changes and running main java file
Went wrong: nothing



### Entry N — <step name>
Prompt(s):   what I asked (paste the key prompt, or summarize)
Result:      ACCEPTED or REJECTED. What the diff changed, in 1–2 lines
Verified by: what I actually did (ran java Main.java, pressed the
             keys, ran the test, watched the window) and what I saw
Went wrong:  nothing / scaffold flake / spec gap / knowledge gap /
             capability limit. What you did next. 

Prompt: 1) Make the characters slightly smaller, 2) make enemies. animeate them Add attack pattern, 3) move the png files you use to the base folder
Result: REJECTED. It made the animation buggy. The added characters swung their sword too early. Resizing logic made it slower and momentarily stopped main drawing animation, which made it appear laggy
Verified by: Ran Main.java and tested differnet game cases
Went Wrong: 
(additional, wanted to add) Observation: I have seen that AI struggles when multiple tasks given to it at once. In example, I gave it 3 different tasks and it took Qwen a lot of time to fix the errors and bugs. In the end, it was still unplayable

Prompt: Review the code. Then, introduce a game map. You can use assets that are present in current folders.
Result: REJECTED. AI failed to produce an actual map. There are some houses here and there. Characters also moved on top of the assets
Verified by: ran Main.java
Went Wrong: limited prompting. Later, with more detailed prompt, it managed to generate a decent game map.


Prompt: When I press q, change the character type from the current one into a differentone (such as archer)
Result: REJECTED. It didn't introduce archer attack animation
Verified by: ran Main.java, pressed q, and clicket k. It swung its sword instead of shooting arrows
Went wrong: limited prompting. I should have mentioned ai to change its attack style too

images from:
https://pixelfrog-assets.itch.io/tiny-swords