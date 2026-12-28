# Original map plan
Nightfall Citadel has fixed plaza, utility corner, rank hall and fame hall. Mirror Vault is the isolated editor.

Each of the 17 kits in REQUIREMENTS §5 gets all ten duel designs with kit-specific geometry. Obsidian Court uses arcades, Crimson Crater a volcanic ring, Void Bridge twin suspended spans, Ashen Temple stepped ruins, Violet Foundry furnaces, Eclipse Garden terraces, Shard Basin crystal spires, Raven Keep battlements, Ember Rail a depot and Moon Dial radial markings. Keep decoration outside flat combat lanes. Extend spear lanes, raise flight ceilings, flatten blast arenas and deepen UHC terrain.

Public FFA in kit order uses Blade Square, Split Oak, Hammer Rise, Pike Road, Storm Run, Night Wings, Nether Well, Diamond Baths, Broken Village, Prism Flats, Rift Plain, Deep Quarry, Switchyard, Arrow Vale, Golden Grove, Iron Ring and Last Disc. Dune Fault adds uneven anchor sand. Private and party FFA use isolated variants with protected staging decks and multiple exits.

Use separate void instances with noon and clear weather locked. Bedrock floor below layered terrain, barrier sides and roof. FREE → RESERVED → IN_USE → RESETTING → FREE. Queue when exhausted. After evacuation remove entities and pending hazards, paste budgeted slices and verify bounds, blocks and safe spawns before release. Quarantine errors. FFA swaps every 10 minutes with warnings at 60/10/3 seconds, preserving kit, health and streak under damage protection and clearing tags through CombatCore. Record reset duration and MSPT.

## Generated build

The 190 binary snapshots in server/plugins/DarkCore/templates are 170 duel kit/design combinations, 18 FFA definitions, a lobby and an editor. IDs follow the order in Terrain.java and kits.yml. Each FFA template can be instantiated independently for public and private use. Party and war matches currently use the kit's duel variants. The designs use distinct floor patterns and perimeter structures, a blackstone plaza, lighted towers and protected boundaries. These are procedural practice maps. The architecture and full scenery in the concept list above remain art direction for further detailing.
