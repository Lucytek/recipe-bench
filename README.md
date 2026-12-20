<p align="center"><img src="docs/banner.webp" alt="Recipe Bench" width="700"></p>

<p align="center">
  <a href="https://modrinth.com/mod/recipe-bench">Modrinth</a> ·
  <a href="https://www.curseforge.com/minecraft/mc-mods/recipe-bench">CurseForge</a> ·
  <a href="https://github.com/Lucytek/recipe-bench/issues">Report a bug</a>
</p>

**Create crafting, cooking and anvil recipes in-game with a visual bench. No JSON, no restarts.**

Recipe Bench adds one block for server operators: put the items in, press **Save**, and the recipe works for everyone straight away. Recipes are saved as a normal datapack in the world folder (`world/datapacks/recipebench`).

<p align="center"><img src="docs/crafting.png" alt="Crafting tab" width="700"></p>

## Features
- **Crafting:** 3×3 grid, fixed or free shape, any result and amount
- **Cooking:** one recipe for furnace, blast furnace and smoker, with XP and cooking time
- **Anvil:** custom repair materials, and A + B = C recipes with level cost
- **Item groups (tags):** right-click an ingredient to accept any planks, any copper, from any mod
- **Saved recipes list**, **creative item panel** with search, **one player per bench**
- **Operators only** (permission level 2)

Download it from [Modrinth](https://modrinth.com/mod/recipe-bench) or [CurseForge](https://www.curseforge.com/minecraft/mc-mods/recipe-bench).

## Supported versions
Each Minecraft version is a separate project in its own folder:

| Folder | Minecraft | Loaders | Java |
|---|---|---|---|
| [`1.20.1`](1.20.1) | 1.20.1 | Fabric, Forge | 17 |
| [`1.21.1`](1.21.1) | 1.21.1 | Fabric, NeoForge | 21 |
| [`26.1`](26.1) | 26.1 | Fabric, NeoForge | 25 |
| [`26.2`](26.2) | 26.2 | Fabric, NeoForge | 25 |
| [`26.3`](26.3) | 26.3 | Fabric, NeoForge | 25 |

Fabric versions need [Fabric API](https://modrinth.com/mod/fabric-api).

## Building
Every folder is a [MultiLoader](https://github.com/jaredlll08/MultiLoader-Template) Gradle project (Mojang mappings): shared code in `common`, loader code in `fabric`, `forge` or `neoforge`.

```
cd 1.21.1
./gradlew build
```

Use the Java version from the table above. The jars end up in `fabric/build/libs`, `forge/build/libs` or `neoforge/build/libs`. To try the mod in a dev game: `./gradlew :fabric:runClient` (or `:neoforge:runClient`, `:forge:runClient`).

### Code layout
The five folders share the same structure, so a change can be compared and carried from one version to another. Inside `common/src/main/java/dev/recipebench`:

| File | Role |
|---|---|
| `RecipeBench`, `ModContent`, `RecipeBenchBlock` | Mod constants, registered content, the block |
| `menu/RecipeBenchMenu` | Server side of the bench: slots, buttons, current recipe |
| `menu/GhostSlot`, `GhostTags` | Slots that only hold a copy of the item, and the item group chosen for an ingredient |
| `menu/RecipeListSync` | Sends the saved recipes to the players using a bench |
| `recipe/RecipeStore`, `RecipeLoader` | Saving, deleting and listing recipes; opening a saved one in the bench |
| `recipe/RecipeBuilder`, `RecipeNames`, `RecipeFiles` | Building the recipe, its name, the datapack files |
| `recipe/Anvil*` | The two anvil recipe types and how the anvil applies them |
| `client/RecipeBenchScreen` | The screen: layout, drawing, mouse and keyboard |
| `client/BenchButtons`, `IconToggle` | The bench buttons |
| `client/ItemPicker`, `RecipeList` | Side panels: creative items and saved recipes |
| `client/BenchGraphics` | Minecraft-style panels, slots and arrows |
| `network/BenchNet`, `platform/Platform` | Packets, and what each loader must provide |
| `mixin/AnvilMenuMixin` | Applies the recipes to the vanilla anvil |

## Bugs and ideas
Open an [issue](https://github.com/Lucytek/recipe-bench/issues). Please say your Minecraft version and loader.

## License
[MIT](LICENSE) © 2026 Lucytek. You're free to use it in modpacks.

---

Developed by [Lucytek](https://github.com/Lucytek).
