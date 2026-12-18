# Nomad's Tent (Fabric, Minecraft 26.3)

A 2x2x2 tent with a 5x5 room inside, 4 blocks high.

| Do this | What happens |
| --- | --- |
| Craft: wool on top, wool-string-wool, stick-gap-stick | 1 tent (3 wool, 1 string, 2 sticks) |
| Right-click the ground with it | Pitches the tent with its door facing you and sets your respawn point there |
| Right-click the tent | Go inside |
| Right-click the door flap inside | Go back outside, wherever the tent was last pitched |
| Sneak + right-click the tent with empty hands, or break it | Pack it up. Everything inside is kept |

## Colors and starter tent

- Craft any tent with any dye to recolor it. Everything inside is kept, and the walls inside change to match the next time you enter.
- Each player gets one tent the first time they join a world in Survival.

## Good to know

- Your respawn point stays at your last camp after you pack the tent up. Sleeping in a normal bed outside moves it, as usual, until you next pitch a tent.
- If your camp spot gets filled in, you respawn at the nearest free spot within 6 blocks.
- Every tent has its own interior. Other players can walk into yours.
- Beds inside work at night and skip the night, but don't change your respawn point.
- The walls, floor and ceiling are unbreakable. You can't pitch a tent inside a tent.
- A dropped tent never despawns and survives fire, lava and explosions, but not the void. To recover a lost one, an operator can run
  `/give @s nomadtent:tent[nomadtent:tent_id=0]` (the first tent in a world is 0, the next is 1, and so on).

## Building the jar

**On GitHub, nothing to install:** put this folder in a GitHub repository, including the hidden `.github` folder. Open the
**Actions** tab, wait for the build, and download **Artifacts**.

**On your computer:** install JDK 25, then run `./gradlew build` (`gradlew.bat build` on Windows) in this folder.

The jar is `build/libs/nomad-tent-1.1.0.jar` (not the `-sources` one). Put it in your `mods` folder along with
[Fabric API](https://modrinth.com/mod/fabric-api) for 26.3, using Fabric Loader 0.19.5 or newer. Servers need it too.

## Changing things

- Room size: `WIDTH`, `LENGTH` and `HEIGHT` in `TentRoom.java`. Do this before making a world; rooms already built are not resized.
- Recipe: `src/main/resources/data/nomadtent/recipe/tent.json`
