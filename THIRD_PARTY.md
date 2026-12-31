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

Die historischen Flaggen in `shared/assets/geo/flags` sind selbst gezeichnet (`tools/build_flags.py`, dort `DRAWN`); teils vereinfacht ohne Wappen. Erzeugt mit `python3 tools/build_flags.py <flag-icons>` (braucht Playwright und Pillow, nur beim Erzeugen).

Historische Karten erzeugt mit `python3 -I tools/build_history.py <historical-basemaps> <i18n-iso-countries>` (braucht `shapely`, nur beim Erzeugen). Die Daten stehen unter GPL-3.0, der Lizenztext liegt in `shared/assets/licenses.txt`. Wer die App weitergibt, muss den Quelltext mit anbieten; das öffentliche Repo erfüllt das. Mit den Regeln des App Store verträgt sich die GPL nicht.

Erzeugt mit `python3 -I tools/build_countries.py <world-atlas> <i18n-iso-countries>`. Natural Earth zeigt die tatsächliche Kontrolle, nicht die rechtliche Anerkennung; umstrittene Gebiete sind teils eigene Einträge. Der Hinweis steht im Kartenbildschirm.
