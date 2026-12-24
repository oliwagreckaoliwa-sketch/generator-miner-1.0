# CHANGELOG

## 2026-12-24
- Na prośbę użytkownika cofnięto zmiany z 2026-12-23 (poprawka migotania, nowy skan stref, rogi tworzące strefę od razu, start tylko ze strefami) do stanu 3ad35d9.
- Zostawiono auto eat (ustawienia, HUD, stan EATING).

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
