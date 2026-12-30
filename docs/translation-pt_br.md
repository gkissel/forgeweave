# Brazilian Portuguese glossary

The fixed choices behind `src/main/resources/assets/forgeweave/lang/pt_br.json`. Use these words in new
texts, in the wiki's Portuguese pages and in release notes. `TranslationTest` keeps the file in step with
English: same keys, same placeholders, same numbers, nothing left in English except the names it lists.
`BookTextFitTest` and `PlannerTitleTextTest` measure the texts that have a fixed width.

## Rules

1. **Vanilla words first.** An item, block, effect, enchantment or creature from the game has the name
   the game gives it in Portuguese: Bancada de Trabalho, Ardosiabissal, Decomposição (Wither), Peso-Pena
   (Feather Falling), Sentinela (Warden), Repulsão (Knockback).
2. **Then the words players already know.** Tinkers' Construct has Portuguese files, and where theirs is
   a good word it stays: Fundição, Mesa de Fundição, Molde, Torneira, Forja de Ferramentas.
3. **Another mod's things have that mod's Portuguese name**, so the player finds them: Aço Sombrio
   (Dark Steel), Encaixe (Apotheosis' socket), Calculadora de Processamento. A mod with no Portuguese
   file keeps its English name.
4. **Material names.** A real substance is translated: Cobalto, Latão, Ferro-Gusa. A one-word invented
   name stays as it is, for ores and alloys alike: Duskspar, Truesteel, Manyullyn, Knightslime. A name
   of several plain words is translated: Pedra Cadente (Starfall Stone), Slime da Rainha, Ouro Rosé.
   Keeping the invented names means one name to search for in JEI, on the wiki and in chat.
5. **"Você", short sentences, no slang.** Buttons are verbs or nouns of one or two words.
6. **Numbers as the game prints them**, with a decimal point (`2.5`), because the stats beside them come
   from code with one. Seconds, never ticks. A percentage stays a percentage.
7. **Item before material.** `tooltip.forgeweave.part_name` is `%2$s de %1$s`, which gives "Picareta de
   Cobalto" and "Martelo de Pedra-Ferro". Name parts so that "de" reads well after them.
8. **Gender.** A message that takes a tool's name cannot know its gender, so it puts the name after a
   colon or at the start: "Você dominou esta ferramenta: %s!".
9. No em dashes.
10. **Config labels** have about 150 pixels, some 26 letters. The config screen cuts a longer one.

## Why "Fundição"

"Fornalha" is the easy word for the smeltery in conversation, but the game uses it for the furnace, and
this mod's texts need both in the same sentence ("o minério derrete em mais metal do que uma fornalha
devolve"). There is also a Seared Furnace, which really is a kind of furnace and is a **Fornalha
Carbonizada**. "Alto-Forno" is taken by the blast furnace. "Fundição" is free, says what the block does,
and is what the Portuguese files of Tinkers' Construct have called it for years.

## Smeltery and casting

| English | Portuguese | Note |
| --- | --- | --- |
| Smeltery | Fundição | see above |
| Core | Núcleo | |
| Standard, Nether, End, Deep Core | Núcleo Comum, do Nether, do End, Profundo | "Comum" because "Padrão" is the pattern |
| Tier, level | Nível | |
| Seared (bricks, tank, ...) | Carbonizado | |
| Grout | Argamassa | |
| Seared Furnace, Seared Reservoir | Fornalha Carbonizada, Reservatório Carbonizado | |
| Drain, duct, chute | Dreno, duto, calha | |
| Faucet, channel | Torneira, canal | |
| Cast (item), clay cast | Molde, molde de argila | |
| Casting | Moldagem; the verb is "moldar" | |
| Casting Table, Casting Basin | Mesa de Fundição, Bacia de Fundição | |
| Seared Caster, Alloy Caster | Moldador Carbonizado, Moldador de Ligas | |
| Caster Hub | Hub de Moldadores | "Central" did not fit beside the count on its screen |
| Melt, molten | Derreter, derretido | |
| Alloy | Liga | |
| Energized Tank, overdrive | Tanque Energizado, turbo | "Sobrecarga" did not fit beside the switch |
| Fuel sample, batch, leftover fluid | Amostra de combustível, leva, sobra de fluido | |

## Stations

| English | Portuguese |
| --- | --- |
| Tool Station, Tool Forge | Estação de Ferramentas, Forja de Ferramentas |
| Their screens' titles | Estação, Forja (the row has 60 pixels) |
| Part Builder | Entalhador de Peças |
| Crafting Station | Estação de Fabricação |
| Stencil Table | Mesa de Padrões |
| Pattern, blank pattern | Padrão, padrão em branco |
| Pattern Chest, Part Chest | Baú de Padrões, Baú de Peças |
| Modifier Worktable | Bancada de Modificadores |
| Drying Rack | Varal de Secagem |
| Tool Planner, blueprint | Planejador de Ferramentas, projeto |
| Planner and Assemble (buttons) | Planejar, Montar |

## Tools, parts and armor

A tool or armor **part** is a "peça". An armor **piece** is never one: it is an "item de armadura", or an
"item vestido" where the text counts what is worn. The two meet in the same sentences ("Um item de armadura
leve tem duas peças"), so do not mix them. "Parte" is only a share or a portion ("Parte da fundição não está
carregada").

| English | Portuguese |
| --- | --- |
| Tool Handle, Tough Tool Rod | Cabo, Cabo Reforçado |
| Tool Binding, Tough Binding | Ligamento, Ligamento Reforçado |
| Large Plate, Sign Plate, Pan | Placa Grande, Painel de Placa, Fundo de Frigideira |
| Bowlimb, Bowstring, Fletching | Braço de Arco, Corda de Arco, Empenagem |
| Plating, maille | Revestimento, malha |
| Heavy armor | Armadura pesada |
| Shard (Part Builder change) | Lasca |
| Shard, clump, dirty dust (Mekanism forms) | Estilhaço, aglomerado, pó sujo |
| Small dust, tiny dust | Montinho de pó, pitada de pó |
| Sharpening Kit | Kit de Afiação |
| Hatchet, Lumber Axe, Battleaxe, Throwing Axe | Machadinha, Machado de Lenhador, Machado de Batalha, Machado de Arremesso |
| Mattock, Excavator, Vein Hammer | Enxadão, Escavadora, Martelo de Veio |
| Broadsword, Longsword, Cleaver, Rapier | Espada Larga, Espada Longa, Cutelo, Florete |
| Battlesign, Warmace, Halberd, Spear, Trident | Placa de Guerra, Maça de Guerra, Alabarda, Lança, Tridente |
| Jab, throw, dash (Trident) | Estocada, arremesso, avanço |
| Glaive, Kama, Katana, Kunai, Shuriken | unchanged |

## Rules of the game

| English | Portuguese | Note |
| --- | --- | --- |
| Trait | Traço | |
| Modifier, modifier slot | Modificador, slot de modificador | |
| Mining level | Nível de mineração | |
| Overslime | Camada de Slime | feminine; lower case inside a sentence |
| Embossing, embossment | Gravação; the verb is "gravar" | |
| Fortified | Fortificado | |
| Socket | Encaixe | |
| Armor toughness | Resistência da armadura | vanilla's word |
| Knockback resistance | Resistência à repulsão | vanilla's word |
| Per piece worn, full set | Por item vestido, no conjunto completo | |
| `-ward` traits | `Guarda-` | Guarda-Fogo, Guarda-Raio, Guarda-Veneno |
