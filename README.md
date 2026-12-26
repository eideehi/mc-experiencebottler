# Experience Bottler - Minecraft Mod for Fabric

Save your experience points (XP) before a risky trip or an enchantment. Use the [Experience Bottler](#experience-bottler) to put an exact amount of XP into a glass bottle and drink it later. The [Experience Keg](#experience-keg) stores XP in bulk and releases orbs you can use for Mending.

Watch the [Experience Bottler demo on YouTube](https://youtu.be/ZzoxheKCyHI) to see how to store XP before mining, fill bottles from an Experience Keg, and save XP when enchanting. English and Japanese captions are available.

[![Watch the demo on YouTube — an Experience Bottler on top of an Experience Keg](docs/images/readme/demo-thumbnail.png)](https://youtu.be/ZzoxheKCyHI)

## How to install

1. Install [Fabric Loader](https://fabricmc.net/) for your Minecraft version.
2. Download Experience Bottler from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/experience-bottler) or [Modrinth](https://modrinth.com/mod/Uq7u1hDy) and get [Fabric API](https://modrinth.com/mod/P7dR8mSH) for the same Minecraft version.
3. Put both JARs in the `mods` folder. For multiplayer, install them on the server and on each player's client.

For Minecraft **26.4.x**, this build requires Fabric Loader **0.20.1** or later and Fabric API **0.169.2+26.4** or later.

## Recipes

Place a **glass bottle** for the bottler or a **barrel** for the keg in the center of a crafting table. Fill the other eight slots with iron ingots.

| Experience Bottler | Experience Keg |
| --- | --- |
| ![Glass bottle surrounded by 8 iron ingots](docs/images/readme/recipe-experience-bottler.png) | ![Barrel surrounded by 8 iron ingots](docs/images/readme/recipe-experience-keg.png) |

## How to use

### Experience Bottler

1. Right-click the bottler. The top row shows the available XP and its source (you or a keg).
2. Put an empty glass bottle in the upper slot on the left.
3. Enter the amount to bottle in **Bottling Experience**, or enter how much to leave behind in **After Experience**. The other field updates automatically.
4. Take the **Bottled Experience** from the lower slot. In Survival, this uses one glass bottle and deducts the XP shown in **Bottling Experience**.

Shift-click the result to fill multiple bottles with the same amount. If you entered **After Experience**, bottling stops at the balance you chose.

Click **XP** beside a field to switch it to **Lv**. Each field has its own toggle.

- To bottle enough XP to go from level 0 to level 2, set **Bottling Experience** to `2` in **Lv** mode. This stores 16 XP regardless of your current level.
- To keep level 30 for enchanting, set **After Experience** to `30` in **Lv** mode. This bottles only the surplus.

Hover over a filled bottle to see its XP and the level you'd reach by drinking it. Hold the use button to drink it and gain the XP directly. Bottles with the same XP amount stack up to 64.

In Survival, use a stone pickaxe or better to recover the bottler.

#### Bottling from a keg

Place the bottler directly above or below a keg. To place it on top, right-click the keg with the bottler **without sneaking**.

When you open the bottler, it uses the keg directly below it, even if that keg is empty. If there's no keg below, it checks directly above. It uses your own XP only when neither position has a keg.

### Experience Keg

**Kegs are shared.** Any player can store XP, release it, or bottle it with a connected bottler. The keg has no menu. Each action shows the remaining XP above your hotbar.

| Action | Result |
| --- | --- |
| Right-click with an empty main hand | Store your progress toward the next level. If your XP bar is empty and you're above level 0, store one full level. |
| Right-click with Bottled Experience in your main hand | Pour one bottle into the keg. In Survival, you get the glass bottle back. |
| Sneak and right-click with any item or an empty hand | Release XP orbs in front of the keg, up to the amount you need for the next level. If the keg holds less, it releases everything. |

Right-clicking with any other item uses it as usual unless you're sneaking.

For **Mending**, hold the damaged item while releasing orbs. Drinking a bottle bypasses Mending. Wait for the orbs to reach you before clicking again. Other players can pick them up, and uncollected orbs eventually disappear.

Breaking a keg keeps its XP in the dropped item. Hover over the item to check the stored amount, then place it to restore the XP.

### XP limits

- **Bottles** hold 1 to 2,147,483,647 XP each. The result slot stays empty if the source has too little XP.
- **Player XP** calculations support up to 2,147,483,647 XP. You can't drink a bottle that would put you over this limit. Above it, the keg refuses deposits from your XP bar and the bottler can't draw from you in Survival.
- **Kegs** can hold more than 2,147,483,647 XP. You can still bottle XP from a keg when you're over the player limit. At level 21,863 or higher, you can't release orbs from a keg.

## Languages

| Language | Translators | Status |
| --- | --- | --- |
| en_us | Translation Tools | 100% |
| ja_jp | EideeHi | 100% |
| fr_fr | ɪѕнɪ_ѕαʍα, Translation Tools | 100% |
| es_es | Bruno Collazo, Translation Tools | 100% |

## Development tests

Use JDK 25. Run `./gradlew build` to build the mod and run unit tests and server GameTests.

Run `./gradlew runClientGameTest` from a graphical session to run client GameTests locally. On Linux with Mesa, you can run them without a visible window using `SDL_VIDEO_DRIVER=offscreen ALSOFT_DRIVERS=null ./gradlew runClientGameTest`. The tagged release workflow runs the client tests before publishing.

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
