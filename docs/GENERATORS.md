# Moduł generatorów (AutoMiner Ultimate)

Bot chodzi wokół zaznaczonych generatorów. **Niszczysz je sam** - mod tylko wykrywa, które się zregenerowały,
podchodzi do nich, a gdy narzędzie jest zużyte, idzie do kowadła i klika slot naprawy w menu serwera.

## Integracja (jedna linijka)

Samodzielny mod (Minecraft 1.21.11, Yarn `1.21.11+build.6`). Nie łącz go z jednoczesnym chodzeniem innych botów - oba sterują klawiszami ruchu.

## Menu (klawisz G)
Cztery zakładki w designie AutoMiner Ultimate: **Dashboard** (START/STOP, statusy, szybkie ustawienia), **Generators** (lista, dodawanie, skan, usuwanie),
**Auto Repair** (kowadło, progi, słowo kluczowe/slot przycisku naprawy), **Settings** (ruch, HUD, podświetlenia, akcent).
Skróty: G menu, H start/stop; pozostałe w Opcje → Sterowanie → Generator Miner.
W świecie: zielony obrys = generator gotowy, czerwony = czeka, żółty = cel bota, fioletowy = kowadło.

## Strefy (zalecane)
Zamiast klikać pojedyncze bloki zaznaczasz **miejsce** z generatorami:
- **AUTO ZONE** (zakładka Zones lub `/gen zone auto <promień>`): patrz na jeden blok generatora - strefa obejmie wszystkie takie same bloki w promieniu.
- **Ręcznie:** `/gen zone pos1` (patrząc na pierwszy róg), opcjonalnie `/gen zone type` (typ bloku do filtra), potem `/gen zone pos2`
  (drugi róg od razu tworzy strefę). `/gen zone pos1` jeszcze raz = anuluj zaznaczanie. Bez filtra strefa przyjmuje każdy blok (poza powietrzem, płynami i nie do wykopania).
- `/gen zone list`, `/gen zone remove [numer]` (bez numeru: strefa z blokiem pod celownikiem), `/gen zone clear`.
Bot idzie do najbliższego gotowego bloku ze stref i staje w zasięgu; Ty niszczysz bloki. Niebieski obrys = strefa, zielone = gotowe bloki.
Limit: 60000 bloków na strefę.

## Konfiguracja na serwerze (komendy czatu)

1. Stań przy generatorach, patrz na jeden i wpisz `/gen scan 10` (zaznacza wszystkie bloki tego typu w promieniu 10),
   albo `/gen add` dla pojedynczego bloku. `/gen remove` usuwa zaznaczenie, `/gen clear` czyści wszystko.
2. Patrz na kowadło: `/gen anvil`.
3. `/gen start` - start, `/gen stop` - stop, `/gen toggle`, `/gen status`.

## Ustawienia `/gen set ...`

| Komenda | Znaczenie | Domyślnie |
|---|---|---|
| `reach <1.5-4.5>` | jak blisko stajemy | 3.5 |
| `threshold <0.01-0.9>` | naprawa gdy zostało tyle % wytrzymałości | 0.10 |
| `mindurability <n>` | albo gdy zostało tyle użyć | 15 |
| `keyword <tekst>` | słowa (po przecinku) szukane w nazwie/opisie przycisku naprawy | napraw,repair |
| `slot <n>` | slot awaryjny, gdy keyword nie pasuje (-1 = brak) | -1 |
| `delay <ticki>` | czekanie po otwarciu menu | 12 |
| `timeout <s>` | po ilu s pominąć generator, którego nie zniszczysz | 90 |
| `sprint true/false` | sprint podczas chodzenia | true |
| `face true/false` | obracanie kamery w stronę generatora | false |
| `repair true/false` | włącz/wyłącz naprawę | true |

Jeśli bot nie znajdzie przycisku naprawy, wypisze na czacie sloty menu (`numer=nazwa`) - wtedy ustaw `/gen set slot <numer>`.

## Jak działa

- Generator jest "gotowy", gdy w jego pozycji stoi znowu ten sam blok, który zaznaczyłeś.
- Wybiera najbliższy gotowy generator, szuka drogi (A*, bez wody/lawy/ognia) i staje w zasięgu z widocznością.
- Gdy zniszczysz generator, wybiera następny gotowy. Jeśli żaden nie jest gotowy, czeka.
- Naprawa: sprawdza przedmiot w ręce. Gdy zużyty, idzie do kowadła, klika prawym, w menu klika slot naprawy, zamyka menu.
- Naprawa nie pomogła 2 razy lub brak drogi → naprawa wyłączona do ponownego `/gen start` (komunikat na czacie).
- Dane zapisują się w `config/generator-miner.json`.

## Uwagi

- Bot używa zwykłych klawiszy i zwykłych kliknięć (bez pakietów, bez obchodzenia zabezpieczeń). Zasady serwera dotyczące automatyzacji sprawdź sam.
- Kod nie był kompilowany lokalnie - pierwszy build na GitHub Actions może pokazać drobne błędy API; wklej je, poprawię.
