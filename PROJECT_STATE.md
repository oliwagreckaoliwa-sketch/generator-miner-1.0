# PROJECT_STATE - Generator Miner

Ostatnia aktualizacja: 2026-12-23

## Cel
Samodzielny kliencki mod Fabric (Minecraft 1.21.11): bot chodzi do zregenerowanych generatorów, czeka aż gracz je zniszczy,
naprawia narzędzie przy kowadle (klik w slot menu serwera). Osobny mod od AutoMiner Ultimate; ten sam design UI.

## Stan techniczny
- Minecraft 1.21.11, Java 21, Yarn 1.21.11+build.6, Loom 1.14.10, Fabric API 0.141.6+1.21.11. Mod id `generator_miner`.
- Własna przestrzeń nazw `genminer.*` (brak kolizji klas z AutoMiner Ultimate - oba mody mogą działać razem).
- Build: GitHub Actions, artefakt `generator-miner-1.21.11`; błędy kompilatora trafiają do adnotacji joba. Ostatni build OK (b4c4193).

## Moduły
- `genminer.nav` - pathfinding A* (czysta Java w NavWorld/AStar/GoalNear, testowana w `tools/navtest`) + warstwa MC (McSource, PathFollower, Navigator, GoalReach).
- `genminer.generators` - GeneratorBot (maszyna stanów), GenData (dane, strefy, ustawienia, JSON), Zones (skaner stref), GenActions (wspólne akcje), GenCommands (/gen), GeneratorModule (rejestracje).
- `genminer.gui` - menu (G): Dashboard, Zones, Blocks, Auto Repair, Settings; Ui/Draw skopiowane 1:1 z AutoMiner Ultimate.
- `genminer.hud` - HUD; `genminer.render.Highlights` - obrysy generatorów/kowadła/celu; `genminer.keybinds` - skróty; `genminer.notifications` - toasty.
- Konfiguracja: `config/generator-miner.json`.

## Zachowanie bota (2026-12-23)
- Chodzenie: cel nawigacji ma zapas 0,6 bloku (ARRIVED = realny zasięg); w AT_GEN histereza (zasięg +1 blok, wyjście po ~12 tickach); jeśli inny gotowy blok jest w zasięgu (też nad głową), bot czeka przy nim zamiast iść.
- Zones: na liście zostaje 1500 najbliższych oczom bloków (posortowane), liczba wszystkich gotowych osobno.
- Auto eat: głód <= próg (domyślnie 2) -> stop chodzenia, złote jabłko (zwykłe, potem zaklęte; także z głównego ekwipunku przez wymianę slotu), potem wznowienie. Brak jabłek -> bot się zatrzymuje.
- Rogi: róg 1 ustawia, róg 1 ponownie = anuluj; róg 2 od razu tworzy strefę.

## Weryfikacja
- Jądro pathfindingu: 12 scenariuszy bez Minecrafta - OK.
- Kompilacja: OK (b4c4193). W grze/na serwerze: NIESPRAWDZONE (menu, HUD, obrysy, chodzenie, klikanie menu naprawy).

## Zasady
- Bez omijania antycheata/zabezpieczeń serwera; ruch zwykłymi klawiszami, kliknięcia zwykłym klikiem w slot. Bez haseł/tokenów w repo.
