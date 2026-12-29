# CHANGELOG

## 2026-12-29 (auto rejoin)
- Nowe: auto rejoin po wyrzuceniu z trybu (`AutoRejoin`). Gdy bot działa, a w ręce jest kompas (lobby) przez ~2 s: bot zatrzymuje się, klika kompas prawym, w menu wybiera slot z tekstem `boxpvp-practice`, po wejściu wpisuje `/warp bezpieczna`, czeka 5 s i wznawia bota.
- Domyślnie wyłączone. Włączanie: Settings albo `/gen rejoin [true|false]`; test ręczny: `/gen rejoin now`.
- Ustawienia: `/gen set rejoinmenu <tekst>`, `/gen set rejoincmd <komenda>`, `/gen set rejoinwait <1-60>`. Dopasowanie slotu ignoruje wielkość liter i znaki specjalne (nazwa + lore).
- Do 3 prób; po nieudanych próbach zatrzymuje się z komunikatem (a gdy nie znajdzie slotu, wypisuje sloty menu na czacie).
- Nie obsługuje pełnego rozłączenia do ekranu tytułowego (tylko wyrzucenie do lobby).

## 2026-12-28 (lot elytrą)
- Nowe: lot elytrą z fajerwerkami z ekwipunku do odległych celów (`ElytraFlight`). Włączany w Settings, na Dashboardzie (FLY) albo `/gen fly [true|false]`; domyślnie wyłączony.
- Kiedy lata: cel dalej niż próg (`flyMinDistance`, domyślnie 48, `/gen set flydist <n>`) albo cel w innej strefie niż ta, w której stoisz (`flyBetweenZones`, `/gen set flyzones <true|false>`).
- Fajerwerk (najpierw bez wybuchów) jest wybierany na pasku tylko na czas lotu (z ekwipunku przez wymianę slotu), potem przywracany jest poprzedni slot.
- Start zwykłym skokiem + drugi skok w powietrzu; kamera obracana krok po kroku; fajerwerk odpalany gdy prędkość spada; bliżej niż 32 bloki tylko szybowanie, od 14 bloków lądowanie; unoszenie nosa przed terenem.
- Wymaga: elytra założona na klatkę piersiową (sprawna) i fajerwerki w ekwipunku; inaczej lot jest wyłączany na 30 s z komunikatem. Przy przerwanym locie bot idzie pieszo.

## 2026-12-28 (gałąź mc-26.2 - port na Minecraft 26.2)
- Osobna gałąź `mc-26.2`: Minecraft 26.2, Java 25, Fabric Loader 0.20.1, Fabric API 0.161.2+26.2, Loom 1.20.2 (wtyczka `net.fabricmc.fabric-loom`, bez mappingów, `implementation` zamiast `modImplementation`), Gradle 9.9.0.
- Źródła zmigrowane z Yarn na nazwy Mojang narzędziem `migrateMappings` (CI), potem ręcznie dostosowane do API 26.2:
  GuiGraphics -> GuiGraphicsExtractor (`text`, `extractRenderState`), `Minecraft.gui.screen()/setScreen`, ClickType -> ContainerInput,
  ClientCommandManager -> ClientCommands, KeyBindingHelper -> KeyMappingHelper, HudRenderCallback -> HudElementRegistry,
  obrysy w świecie przez Gizmos + `LevelRenderEvents.BEFORE_GIZMOS` (stare WorldRenderEvents/ShapeRenderer nie istnieją), `sendSystemMessage`.
- Release z gałęzi: tag `latest-26.2` (jar `generator-miner-26.2.jar`). Gałąź `main` nadal 1.21.11 (tag `latest`).

## 2026-12-28
- Przywrócono zmiany z 2026-12-23 (anulowano cofnięcie z 12-24): poprawka migotania, skan najbliższych bloków, drugi róg tworzy strefę, start samymi strefami, auto eat.
- Auto eat i auto dig jako przełączniki: Settings, przyciski na Dashboardzie, komendy `/gen eat [true|false]`, `/gen dig [true|false]`, skróty (bez przypisania).
- Pole "Repair command" w zakładce Auto Repair (`/gen set repaircmd <komenda>` / `clear`): bot wysyła komendę zamiast iść do kowadła; jeśli otworzy menu, klika slot naprawy (słowo kluczowe/slot).
- Auto dig (domyślnie wyłączony): bot sam kopie gotowe bloki w zasięgu partiami po N (domyślnie 3, `/gen set digbatch`), potem szuka następnej partii. Stan DIGGING.

## 2026-12-23
- Naprawa migotania WAITING FOR YOU <-> WALKING: cel nawigacji z zapasem 0,6 bloku, histereza w AT_GEN, przełączanie na inny blok w zasięgu.
- Wykrywanie bloków nad graczem/wyżej: skan stref zachowuje 1500 najbliższych oczom bloków (było 3000 pierwszych w kolejności x,y,z), dystans liczony od oczu, bot najpierw sprawdza bloki już w zasięgu.
- `/gen start` działa też gdy są tylko strefy (wcześniej wymagał pojedynczych bloków).
- Auto eat: nowe ustawienia `autoEat` (domyślnie włączone) i `eatBelow` (domyślnie 2) w Settings; linia Food w HUD; stan EATING.
- Rogi stref: drugi róg od razu tworzy strefę, róg 1 ponownie = anuluj. Usunięto przycisk CREATE ZONE, komendę `/gen zone create` i skrót zone_create.

## 2026-12-22 (strefy)
- Strefy generatorów zamiast pojedynczych bloków: prostopadłościan + opcjonalny filtr typów (pusty = każdy blok).
- Tworzenie: AUTO ZONE (jedno kliknięcie: obejmuje wszystkie takie same bloki w promieniu wokół bloku pod celownikiem)
  albo dwa rogi + CREATE ZONE (+ opcjonalny filtr typów). Komendy `/gen zone pos1|pos2|type|types clear|create|auto|list|remove|clear`.
- `Zones` skanuje strefy w pobliżu co ~0,5 s (cache); gotowy blok = pasuje do filtra, nie powietrze/płyn, możliwy do wykopania.
- Bot celuje w najbliższy gotowy blok ze stref (obok pojedynczych bloków); zakładki: Zones (nowa) i Blocks (pojedyncze bloki).
- HUD/Dashboard: liczba gotowych bloków i stref; obrysy: niebieski = strefa, zielony = gotowe bloki.
- Skróty (bez przypisania): róg 1, róg 2, utwórz strefę, auto-strefa.

## 2026-12-22
- Osobny mod "Generator Miner" (id `generator_miner`), przestrzeń nazw `genminer.*`.
- Menu (G) w tym samym designie co AutoMiner Ultimate: Dashboard, Generators (lista, dodawanie, skan, usuwanie, CLEAR ALL z potwierdzeniem),
  Auto Repair (kowadło, progi, słowo kluczowe/slot, REPAIR NOW), Settings (ruch, HUD, podświetlenia, powiadomienia, akcent).
- HUD, toasty, obrysy w świecie (zielony = gotowy, czerwony = czeka, żółty = cel, fiolet = kowadło), skróty klawiszowe.
- Statystyki sesji (cykle, naprawy, czas), wymuszona naprawa z menu.
- Wspólne akcje `GenActions` dla komend, skrótów i menu.

## 2026-12-21
- Wydzielono samodzielny mod z AutoMiner Ultimate (nawigacja + generatory).
