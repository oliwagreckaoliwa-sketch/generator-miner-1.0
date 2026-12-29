# DECISIONS

- 2026-12-21: Osobny mod bez zależności od Auto Minera (domyślny wybór, użytkownik nie wskazał innego).
- Wspólne z AutoMiner Ultimate: decyzje o pathfindingu, ręcznym zaznaczaniu generatorów i klikaniu slotu naprawy.
- 2026-12-22: Zaznaczanie MIEJSC (stref) zamiast pojedynczych bloków; pojedyncze bloki zostają jako zakładka Blocks. Strefa = prostopadłościan (limit 60000 bloków) + filtr typów; pusty filtr = każdy blok.
- 2026-12-22: AUTO ZONE = obwiednia wszystkich bloków tego samego typu w promieniu wokół bloku pod celownikiem.
- 2026-12-22: Skan stref co 10 ticków, tylko strefy w promieniu 128 bloków, limit 3000 bloków na strefę.
- 2026-12-22: Ultimate Miner i Generator Miner to dwa osobne mody; design UI ten sam (Ui/Draw skopiowane), ale osobna przestrzeń nazw `genminer`, by uniknąć kolizji klas.
- 2026-12-22: UI po angielsku (jak w Ultimate Miner), komunikaty czatu po polsku.
- 2026-12-22: Przyciski menu wymagające bloku pod celownikiem (ADD BLOCK, SET ANVIL) korzystają z ostatniego celu celownika i zamykają menu.
- 2026-12-22: CLEAR ALL wymaga drugiego kliknięcia w ciągu 4 s (potwierdzenie).
- 2026-12-22: Domyślne skróty: G menu, H start/stop; reszta bez przypisania.
- 2026-12-23: GoalReach dostaje reach-0,6 (zapas), a stan AT_GEN ma histerezę (reach+1, ~12 ticków), by uniknąć migotania WALKING/WAITING.
- 2026-12-23: Skan stref trzyma 1500 NAJBLIŻSZYCH oczom bloków (kopiec), a nie pierwsze w kolejności skanowania.
- 2026-12-23: Auto eat używa interactItem (bez klikania w blok) + przytrzymanego klawisza użycia; jabłko z głównego ekwipunku wymieniane slotem paska i wymieniane z powrotem.
- 2026-12-23: Drugi róg tworzy strefę natychmiast; róg 1 (lub ten sam blok jako róg 2) przy ustawionym rogu 1 = anulowanie.
- 2026-12-28: Użytkownik kazał wrócić do nowej wersji (z 12-23); wpisy z 12-24 o cofnięciu są nieaktualne.
- 2026-12-28: Naprawa komendą ma pierwszeństwo przed kowadłem, gdy pole komendy jest niepuste; kowadło nie jest wtedy wymagane.
- 2026-12-28: Auto dig = partia do N (domyślnie 3) najbliższych widocznych bloków w zasięgu, kopanych po kolei zwykłym kopaniem (updateBlockBreakingProgress); domyślnie wyłączony.

- 2026-12-28: Port na 26.2 jako osobna gałąź `mc-26.2` (nie da się współdzielić źródeł: Yarn 1.21.11 vs nazwy Mojang 26.2). Poprawki z `main` trzeba przenosić ręcznie (cherry-pick z podmianą nazw).
- 2026-12-28: Obrysy w świecie w 26.2 przez Gizmos (BEFORE_GIZMOS); przy błędzie rysowania obrysy same się wyłączają z komunikatem (nie crashują gry). Do sprawdzenia w grze.
- 2026-12-28: Lot elytrą tylko do celów dalszych niż próg lub w innej strefie; domyślnie wyłączony. Nie zakładamy elytry z ekwipunku automatycznie (ryzyko podmiany napierśnika) - wymagamy założonej.
- 2026-12-28: Podczas lotu auto eat jest wstrzymane (stan FLY nie jest w grupie przerywanej jedzeniem).
- 2026-12-29: Auto rejoin wykrywa lobby po kompasie w ręce przy działającym bocie (40 ticków). Brak wykrywania po treści czatu/świecie - proste i niezależne od serwera. Pełny reconnect z ekranu tytułowego nie jest zaimplementowany.
