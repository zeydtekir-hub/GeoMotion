# Fremde Bestandteile

GeoMotion ist ein veränderter Fork von [AbsentMotion](https://github.com/Comett1225/AbsentMotion) 6.1.1, Commit `fc2979a24146d6b07f7b7c732e9f03b813ad5c77`, Copyright 2026 The AbsentMotion authors, Apache License 2.0 (`LICENSE`, `NOTICE`).

Die vollständigen Lizenztexte stehen in `THIRD_PARTY_NOTICES.md` (von Upstream, Einträge entfernter Bestandteile gestrichen). Diese Datei ist die Übersicht und wird bei jeder Ergänzung gepflegt.

## Bibliotheken in der iOS-App

| Bestandteil | Lizenz |
|---|---|
| Skia, skcms, Wuffs | BSD-3-Clause; Wuffs Apache-2.0 oder MIT |
| FreeType, HarfBuzz, ICU, Expat, libpng, libjpeg-turbo, libwebp, zlib | jeweils permissiv, Einzelheiten in `THIRD_PARTY_NOTICES.md` |
| ncnn, RNNoise | BSD-3-Clause |
| whisper.cpp/ggml, QuickJS, RIFE-Warp-Schicht | MIT |
| LAME | **LGPL-2.0-or-later** |
| FFamp | Apache-2.0; auf FFmpeg beruhende Dateien **LGPL-2.1-or-later** (`third_party/FFamp/LGPL_FILES.md`) |
| Kotlin-Bibliotheken | Apache-2.0 |

## KI-Modelle

| Modell | Zweck | Lizenz | In der IPA |
|---|---|---|---|
| Eigene Modelle für Freistellen und Punktverfolgung, Beat This!, YuNet, NanoTrack | Freistellen, Beats, Gesichter, Verfolgung | Apache-2.0 / MIT | ja |
| Whisper | Untertitel | MIT | nein |
| RIFE 4.25-lite, 4.25, 4.26-large | Zwischenbilder | MIT | nein |
| Real-ESRGAN | Vergrößern | BSD-3-Clause | nein |
| MI-GAN, LaMa | Hintergrund auffüllen | MIT / Apache-2.0 | nein |
| MobileSAM | In Ebenen aufteilen | Apache-2.0 | nein |
| Depth Anything V2 **Small** | Tiefenkarte | Apache-2.0 (größere Varianten nicht) | nein |
| Spleeter | Gesang und Musik trennen | MIT | nein |
| DPDFNet | Rauschen entfernen | Apache-2.0 | nein |

Nachgeladene Modelle kommen von den GitHub-Releases von Upstream, werden per SHA-256 geprüft und lassen sich in den Einstellungen löschen.

## Entfernt oder ersetzt (Phase 1)

| Bestandteil | Was geschah |
|---|---|
| Video Downloader samt CPython, CA-Liste und yt-dlp; DaFont-Suche | entfernt |
| Effektpakete „Toji Motion“ und „Ultra Motion“ samt Logos | entfernt; werden auch nicht mehr aus dem Online-Verzeichnis angeboten |
| Paket „AE“/„Gold Motion“ | heißt „Basics“, eigenes Bild |
| Texturen `bumpmap2-alight-canvas-*` | ersetzt durch selbst berechnete `bumpmap2-weave-a.png`, `-b.png` |
| `tools/alight_fx/overrides.json` | entfernt |
| Effektnamen „Omino …“, Texte mit „Alight Motion“ | neutral benannt; interne Kennungen bleiben für alte Projekte |

LGPL: Für den eigenen Gebrauch unproblematisch. Wird die IPA an andere weitergegeben, müssen Quelltext der LGPL-Teile und eine Möglichkeit zum Neu-Linken angeboten werden; ein öffentliches Repo erfüllt das am einfachsten.

## Online-Dienste

| Dienst | Bedingungen | Nutzung |
|---|---|---|
| MapTiler Cloud (Karten, Ortssuche), Daten auch von OpenStreetMap (ODbL) | [Nutzungsbedingungen](https://www.maptiler.com/terms/cloud/), gelesen am 31.12.2026 | nur mit dem eigenen Schlüssel des Nutzers; im Repo liegen keine Kartendaten und kein Schlüssel |

Das kostenlose MapTiler-Konto gilt nur für nicht kommerzielle Nutzung. Videos sind für Internetkanäle bis 100.000 Abonnenten erlaubt. „© MapTiler“, „© OpenStreetMap contributors“ und beim kostenlosen Konto das MapTiler-Logo müssen sichtbar sein, solange die Karte im Bild ist; die App legt dafür eine eigene Ebene an. Das Logo (`MapTilerLogo.imageset`, von `api.maptiler.com/resources/logo.svg`) ist eine Marke von MapTiler, steht nicht unter der Lizenz dieses Projekts und dient nur diesem Pflichthinweis.

## Ergänzungen von GeoMotion

Icon (`ios/icon.py`), Webtexturen und Paketbilder sind selbst erzeugt. Keine neuen Bibliotheken, Modelle oder Datensätze.

### Kartendaten

| Bestandteil | Lizenz | Nutzung |
|---|---|---|
| [Natural Earth](https://www.naturalearthdata.com/about/terms-of-use/) 4.1, Länder 1:10m | gemeinfrei | Umrisse in `shared/assets/geo/countries.bin` |
| [world-atlas](https://github.com/topojson/world-atlas) 2.0.2 | ISC | Quelle der Natural-Earth-Daten als TopoJSON |
| [i18n-iso-countries](https://github.com/michaelwittig/node-i18n-iso-countries) 7.14.0 | MIT | Ländernamen und ISO-Codes in `shared/assets/geo/countries.tsv`, einzelne Namen angepasst |
| [historical-basemaps](https://github.com/aourednik/historical-basemaps), André Ourednik und Mitwirkende, Commit `2bc211e` vom 1.12.2026 | GPL-3.0 | 59 Weltkarten von 123.000 v. Chr. bis 2012 in `shared/assets/geo/history`; geändert: gleichnamige Gebiete vereint, vereinfacht, Namen übersetzt (`tools/history_names.tsv`), fehlende Namen für Schweiz und Taiwan ergänzt |
| [flag-icons](https://github.com/lipis/flag-icons) 7.10.0, Panayiotis Lipiridis | MIT | moderne Flaggen in `shared/assets/geo/flags`, in PNG umgewandelt |

Die historischen Flaggen in `shared/assets/geo/flags` sind selbst gezeichnet (`tools/build_flags.py`, dort `DRAWN`; teils vereinfacht ohne Wappen) oder gemeinfreie Dateien von Wikimedia Commons (dort `COMMONS`), in PNG umgewandelt. Erzeugt mit `python3 tools/build_flags.py <flag-icons> <Ordner mit den Dateien von Commons als Schlüssel.svg>` (braucht Playwright und Pillow, nur beim Erzeugen). Die Wappen in `emblems` und die Grundfarben in `grounds.tsv` sind aus diesen Flaggen ausgeschnitten; es gilt jeweils die Lizenz der Flagge.

Seit 0.13.0 kommen die in `tools/history_flags.json` aufgeführten Flaggen dazu: Dort steht je Flagge die Quelle, die Lizenz und eine kurze Begründung. `own` heißt selbst gezeichnet (`tools/flags`), die übrigen sind auf Wikimedia Commons als gemeinfrei oder CC0 gekennzeichnet und stehen mit in der Tabelle.

Die Grunge-Struktur `shared/assets/geo/grunge.jpg` (seit 0.14.0) hat der Auftraggeber des Projekts geliefert.

| Flagge | Datei auf commons.wikimedia.org | Lizenz laut Commons |
|---|---|---|
| `austria-hungary` | Ensign of Austro-Hungarian civil fleet (1869-1918).svg | Public domain |
| `brazil-1870` | Flag of Brazil (1870–1889).svg | Public domain |
| `canada-1868` | Flag of Canada (1868–1921).svg | Public domain |
| `canada-1921` | Flag of Canada (1921–1957).svg | Public domain |
| `canada-1957` | Flag of Canada (1957–1965).svg | Public domain |
| `qing` | Flag of China (1889–1912).svg | Public domain |
| `gdr` | Flag of East Germany.svg | Public domain |
| `hawaii` | Flag of Hawaii.svg | Public domain |
| `venice` | Flag of Most Serene Republic of Venice.svg | Public domain |
| `portugal-1830` | Flag of Portugal (1830–1910).svg | Public domain |
| `portugal-1521` | Flag of Portugal (1521).svg | Public domain |
| `portugal-1640` | Flag of Portugal (1640).svg | Public domain |
| `siam-1855` | Flag of Siam (1855).svg | Public domain |
| `tibet` | Flag of Tibet.svg | Public domain |
| `iran-1933` | State flag of Iran (1933–1964).svg | Public domain |
| `persia-1907` | State flag of Persia (1907–1933).svg | Public domain |
| `south-africa-1928` | Flag of South Africa (1928–1994, dark colors).svg | Public domain |
| `afghanistan-1931` | Flag of Afghanistan (1931–1973).svg | Public domain |
| `hungary-1915` | Flag of Hungary (1915-1918, 1919-1946).svg | Public domain |
| `iraq-1959` | Flag of Iraq (1959–1963).svg | Public domain |
| `korea-1899` | Flag of Korea (1899).svg | Public domain |
| `two-sicilies` | Flag of the Kingdom of the Two Sicilies (1816).svg | Public domain |
| `zanzibar` | Flag of the Sultanate of Zanzibar.svg | Public domain |
| `uar` | Flag of the United Arab Republic (1958–1971), Flag of Syria (1980–2024).svg | Public domain |
| `golden-horde` | Golden Horde flag 1339.svg | CC0 |
| `safavid` | Safavid Flag.svg | Public domain |
| `egypt-1882` | Flag of Egypt (1882–1922).svg | Public domain |
| `maratha` | Flag of the Maratha Empire.svg | Public domain |
| `morocco-1666` | Flag of Morocco (1666–1915).svg | Public domain |
| `muscat` | Flag of Muscat.svg | Public domain |
| `afghanistan-1992` | Flag of Afghanistan (1992–2001).svg | Public domain |
| `hong-kong-1959` | Flag of Hong Kong (1959–1997).svg | Public domain |
| `iraq-1991` | Flag of Iraq (1991–2004).svg | Public domain |
| `joseon-king` | Flag of the king of Joseon.svg | Public domain |
| `mexico-1823` | Flag of Mexico (1823-1864, 1867-1893).svg | Public domain |
| `mexico-1893` | Flag of Mexico (1893-1916).svg | Public domain |
| `oman-1970` | Flag of Oman (1970–1995).svg | Public domain |
| `portugal-1495` | Flag of Portugal (1495).svg | Public domain |
| `portugal-1578` | Flag of Portugal (1578).svg | Public domain |
| `portugal-1707` | Flag of Portugal (1707).svg | Public domain |
| `qatar-1936` | Flag of Qatar (1936–1949).svg | Public domain |
| `toyotomi` | Goshichi no kiri.svg | Public domain |
| `yemen-1927` | Flag of the Mutawakkilite Kingdom of Yemen.svg | Public domain |
| `mexico-1934` | Flag of Mexico (1934-1968).svg | Public domain |

Historische Karten erzeugt mit `python3 -I tools/build_history.py <historical-basemaps> <i18n-iso-countries>` (braucht `shapely`, nur beim Erzeugen). Die Daten stehen unter GPL-3.0, der Lizenztext liegt in `shared/assets/licenses.txt`. Wer die App weitergibt, muss den Quelltext mit anbieten; das öffentliche Repo erfüllt das. Mit den Regeln des App Store verträgt sich die GPL nicht.

Erzeugt mit `python3 -I tools/build_countries.py <world-atlas> <i18n-iso-countries>`. Natural Earth zeigt die tatsächliche Kontrolle, nicht die rechtliche Anerkennung; umstrittene Gebiete sind teils eigene Einträge. Der Hinweis steht im Kartenbildschirm.
