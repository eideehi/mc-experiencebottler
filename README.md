# Experience Bottler - Minecraft Mod for Fabric

Add a block that can be used to bottle any quantity of experience points. The bottled experience points can be drunk like a potion, giving the experience points to user. This mod also adds the Experience Keg, a block that stores experience points and releases them as experience orbs.

## How to install

As with other mods, there is nothing special to do, just place the mod files in the mods folder of the environment where Fabric is installed. Also, don't forget about the Fabric API.

## How to use

Experience values can be bottled in any quantity from 1 to 2147483647 into an empty bottle by using the GUI. Up to 64 bottled experience values can be stacked. However, this requires that the quantity of bottled experience must be the same.

A working demo has been uploaded to [YouTube](https://youtu.be/ZtUIFA9R_CE).

[![YouTube thumbnail](docs/images/readme/demo-thumbnail.png)](https://youtu.be/ZtUIFA9R_CE)

## Experience Keg

The Experience Keg stores experience points. It has no GUI and is used by right-clicking it:

- **Right-click with an empty main hand** to store your experience. Each click stores the experience above the start of your current level. At the start of a level, it stores one whole level. If your level and progress represent more than 2,147,483,647 XP, the keg skips the deposit to preserve your experience.
- **Right-click while holding bottled experience in your main hand** to pour one bottle into the keg. You get an empty glass bottle back.
- **Sneak and right-click** to release experience as experience orbs in front of the keg. Each click releases the experience you need to reach your next level, or everything that is left in the keg. This works whatever you hold, so you can hold a tool that should be repaired.

Right-clicking with any other item uses that item as usual, so you can place an Experience Bottler on top of the keg. A bottler placed directly on top of or directly under a keg bottles the keg's experience instead of yours. With a keg on both sides, the one below is used.

Released orbs are ordinary experience orbs: Mending repairs items with them, any player can pick them up, and they disappear if nobody picks them up in time.

Breaking a keg keeps its stored experience in the dropped item, and placing that item restores it.

Recipe: a vanilla barrel surrounded by 8 iron ingots. See [Recipes](#recipes).

## About rare case bugs

The player experience calculation supports up to 2,147,483,647 XP. Above that total, the keg and a survival bottler skip withdrawals from the player. A connected bottler can still draw from its keg. Drinking bottled experience at unusually high levels can exceed the supported range.

## Recipes

### Experience Bottler

![Recipe - Experience Bottler](docs/images/readme/recipe-experience-bottler.png)

### Experience Keg

![Recipe - Experience Keg](docs/images/readme/recipe-experience-keg.png)

## Languages

| Language | Translators | Status |
| --- | --- | --- |
| en_us | Translation Tools | 100% |
| ja_jp | EideeHi | 100% |
| fr_fr | ɪѕнɪ_ѕαʍα, Translation Tools | 100% |
| es_es | Bruno Collazo, Translation Tools | 100% |

## Development tests

Use JDK 25. Run `./gradlew build` to build the mod and run unit tests and server GameTests.

Run `./gradlew runClientGameTest` from a graphical session to run client GameTests locally. The tagged release workflow runs this task under Xvfb before publishing.

## Contacts

[Open an issue](https://github.com/eideehi/mc-experiencebottler/issues) for bug reports, feature requests, and other feedback.

## Credits

- **Dependencies**:
  - [Fabric](https://fabricmc.net/)
- **Translators**:
  - ɪѕнɪ_ѕαʍα (ishi_sama)
  - Bruno Collazo (BrunoCollazo)
- **Contributors**:
  - Kyle Foley (kFo)
  - Ashwin (tester248)

## License

Experience Bottler is developed and released under the MIT license. For the full text of the license, please see the [LICENSE](LICENSE) file.
