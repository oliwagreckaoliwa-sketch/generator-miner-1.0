# PROJECT_STATE - AutoMiner Generators

Ostatnia aktualizacja: 2026-12-21

- Samodzielny mod wydzielony z AutoMiner Ultimate (gałąź `generators-module` tamtego repo to źródło).
- Pakiety: `autominer.nav` (pathfinding), `autominer.generators` (bot, komendy, dane).
- Minecraft 1.21.11, Yarn 1.21.11+build.6, Loom 1.14.10, Fabric API 0.141.6+1.21.11.
- Jądro pathfindingu testowane bez Minecrafta (`tools/navtest`); build wymaga weryfikacji na GitHub Actions po pierwszym pushu.
- Yarn 1.21.11: brak `Entity.getPos()` i `BlockPos.ofFloor`.
