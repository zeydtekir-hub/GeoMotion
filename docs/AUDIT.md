# Audit: AbsentMotion 6.1.1 als Basis für GeoMotion

Grundlage: Commit `fc2979a24`. Geprüft durch Lesen des Quelltexts und Untersuchen der offiziellen IPA 6.1.1. **„Vorhanden“ heißt: im Code gefunden, nicht: auf einem iPhone getestet.**

## Ergebnis

1. **Der iOS-Teil ist brauchbar.** Echte SwiftUI/UIKit-Oberfläche (rund 35 000 Zeilen Swift), gemeinsame Logik in Kotlin, Engine in C++ auf Skia/Metal. Vorschau und Export nutzen dieselbe Engine. Kein Neubau nötig.
2. **Vieles aus dem Auftrag ist schon da**, darunter 269 Effekte, 3D, Partikel, Zersplittern, Biegen, Chroma Key, optischer Fluss, RIFE, Untertitel und Freistellen.
3. **Ganz fehlen vor allem:** Länder und Karten, Morph zwischen beliebigen Formen, RGB-Kurven, LUT, Track Matte, mehrere Textschatten, Kurven als Text, Mehrfachauswahl von Keyframes, HEVC mit Alpha, ElevenLabs.
4. **Einige mitgelieferte Dateien passen nicht zu deinen Rechtsregeln** (Abschnitt „Lizenz“). Ich schlage vor, sie als ersten Schritt von Phase 1 zu entfernen.

## Funktionen

Aufwand relativ: **S** = wenige Dateien, **M** = ein abgegrenztes Modul mit Oberfläche, **L** = mehrere Module samt Engine, **XL** = eigener großer Baustein, **–** = nur prüfen.
Pfade: `K/` = `shared/kotlin/app/absentmotion/`, `C/` = `shared/cpp/`, `S/` = `ios/App/AbsentMotion/`, `E/` = `shared/assets/effects/`.

### Grundlagen (Abschnitt 2)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| iOS/iPadOS 17+ | vorhanden | `ios/App/AbsentMotion.xcodeproj` | – |
| Gleicher Renderer für Vorschau und Export | vorhanden | `C/engine.cpp`, `K/engine`, `K/export/Exporter.kt` | – |
| Vorschauqualität voll, 1/2, 1/4 | vorhanden | `K/editor/PreviewCache.kt`, `S/Editor/Preview.swift` | – |
| 30 fps bei 1080p, 5 Ebenen, 3 Effekte | nicht gemessen | `K/engine/RenderStats.kt` | M |
| Autosave, Wiederherstellung, Versionen | vorhanden | `K/library/Recovery.kt`, `K/library/SaveQueue.kt` | – |
| Unbegrenztes Undo | **Phase 1:** ohne Grenze | `K/editor/EditorState.kt` | – |
| Offline, ohne Konto, Tracking, Wasserzeichen | vorhanden; Netz nur für optionale Dienste und Downloads | `K/library/Community.kt` | S |
| Deutsch, Englisch, Dark Mode | vorhanden, 31 Sprachen | `shared/res/values*` | – |
| Name an einer Stelle änderbar, eigenes Icon, eigene Bundle-ID | **Phase 1:** umgesetzt | `ios/App/Brand.xcconfig`, `ios/icon.py` | – |

### Editor (Abschnitt 3)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Medien aus Fotos und Dateien, GIF, SVG als Shape | vorhanden; HEIC auf dem Gerät prüfen | `K/media`, `K/model/SvgImport.kt`, `S/Editor/MediaBrowser.swift` | – |
| Bild ersetzen ohne Verlust von Keyframes | vorhanden | `K/editor/VideoActions.kt`, `K/model/Media.kt` | – |
| Timeline: schneiden, teilen, trimmen, gruppieren, sperren | vorhanden | `S/Editor/Timeline.swift`, `K/editor/SplitActions.kt` | – |
| Einrasten, Wellenform, Marker, Beat-Erkennung mit Korrektur | vorhanden | `K/audio/Beats.kt`, `K/editor/BookmarkActions.kt`, `S/Editor/BeatMarkerSheet.swift` | – |
| Transformieren mit Zahleneingabe, Achsen, Neigung | vorhanden | `S/Panels/MovePanel.swift` | – |
| Ankerpunkt mit Schnellwahl ohne Sprung | vorhanden | `K/editor/PivotActions.kt` | – |
| Parenting ohne Sprung, Null-Objekt | vorhanden | `K/editor/StructureActions.kt` | – |
| Kreisbezüge verhindern | **Phase 1:** in jeder Tiefe | `K/editor/ParentInheritance.kt` | – |
| Vererbung je Eigenschaft wählbar | **Phase 1:** Position, Rotation, Skalierung, Deckkraft | `K/editor/ParentInheritance.kt`, `C/inheritance.cpp` | – |
| 3D-Kamera, Tiefenunschärfe, Nebel | vorhanden | `K/model/CameraRig.kt`, `S/Panels/CameraPanel.swift` | – |
| Shakes auf Kamera | teilweise: Kamerabewegung „Handheld“ | `K/model/CameraRig.kt` | siehe Shakes |

### Keyframes und Kurven (Abschnitt 4)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Ziehbare Griffe, Überschwingen | vorhanden | `S/Panels/EasingPanel.swift`, `C/easing.cpp` | – |
| Zahleneingabe `x1, y1, x2, y2` | **Phase 1:** umgesetzt | `K/editor/CurveClipboard.kt` | – |
| Geschwindigkeits-Graph | **Phase 1:** umgesetzt, Griffe ziehbar | `K/model/CurveSpeed.kt`, `ios/src/…/panels/SpeedGraph.kt` | – |
| Vorlagen | **Phase 1:** Expo, Back, Halten ergänzt | `K/model/CurveText.kt` | – |
| Eigene Kurven benennen, Favoriten | vorhanden | `S/Panels/EasingPanel.swift` | – |
| Nur Kurve kopieren und einfügen | **Phase 1:** auf beliebige Eigenschaften, Ebenen und Projekte | `K/editor/CurveClipboard.kt` | – |
| Mehrere Keyframes auswählen | **Phase 1:** eigenes Fenster je gewählter Ebene, nicht direkt in der Timeline | `K/editor/KeyChoice.kt`, `S/Panels/KeyChoiceSheet.swift` | – |
| Gespiegelt oder umgekehrt einfügen | **Phase 1:** umgesetzt | `K/editor/CurveClipboard.kt` | – |
| `cubic-bezier(…)` teilen und importieren | **Phase 1:** umgesetzt | `K/model/CurveText.kt` | – |
| Keyframes kopieren, umkehren, strecken, Schleife | vorhanden; Umkehren einer Auswahl in Phase 1 ergänzt | `K/editor/KeyframeCopy.kt`, `K/editor/KeyChoice.kt`, `K/editor/CycleLoop.kt`, `S/Panels/StretchSheet.swift` | – |

### Flow-Zeitlupe (Abschnitt 5)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Tempo per Keyframe, Rückwärts, Standbild | vorhanden, 5–10 000 % | `K/model/SpeedCurve.kt`, `S/Panels/SpeedPanel.swift` | – |
| Wiederholen, Überblenden, optischer Fluss mit Verdeckungen | vorhanden | `C/interpolation.cpp` | – |
| Szenenschnitte nicht interpolieren | teilweise: im Fluss vorhanden, beim KI-Modus ungeprüft | `C/interpolation.cpp`, `K/ai/ClipSmooth.kt` | S |
| Doppelte Frames entfernen (Anime) | fehlt | neu | M |
| Regler Empfindlichkeit, Glättung, Bewegungsunschärfe | fehlt | `C/interpolation.cpp`, `S/Panels/SpeedPanel.swift` | M |
| Hohe Qualität (RIFE) | vorhanden über ncnn/Metal, Tempo auf Gerät messen | `macos/native/rife_metal.mm`, `K/ai/AiSmooth.kt` | – |

### Shakes (Abschnitt 6)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Shake-Effekte | teilweise: 4 Effekte, rund 10 Ein-/Ausgänge | `E/autoshake.json`, `E/quickshake.json`, `E/beatshake.json`, `E/randomjitter.json`, `K/model/Motions.kt` | – |
| 20+ Presets mit einheitlichen Reglern und Seed | fehlt | neu | L |
| Auf Kamera und Beat-Marker setzen | teilweise | `K/editor/BeatLinkActions.kt` | M |
| In Keyframes umwandeln | fehlt | neu | M |
| Eigene speichern | teilweise: allgemeine Effekt-Presets | `K/library/PresetStore.kt` | S |

### Effekte (Abschnitt 7)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Stapel, Reihenfolge, abschalten, Keyframes, kopieren, Presets, Suche, Favoriten | vorhanden | `K/model/Effects.kt`, `S/Effects`, `S/Panels/EffectsPanel.swift` | – |
| 3D-Formen, Buch, Handy, Monitor, Tablet, Kopien, Licht | vorhanden | `C/scenes3d.cpp`, `C/light.cpp` | – |
| 3D-Text mit Abschrägung | teilweise: Extrusion ohne echte Abschrägung | `E/rasterextrude.json` | L |
| 3D-Zerbrechen, Glas, Streuung, Blöcke, Verdampfen | vorhanden | `C/pieces3d.cpp`, `E/fracture3d.json`, `E/brokenglass.json` | – |
| Bruchform wählbar (Voronoi, Dreiecke, Quadrate, Glas) | teilweise | `E/fracture3d.json`, `C/pieces3d.cpp` | M |
| Biegen, Rollen, Flagge, Welle, Knochen | vorhanden | `C/warp.cpp`, `C/bones.cpp` | – |
| Mesh Warp | teilweise: Puppet-Pins, kein Gitter | `K/model/Puppet.kt` | M |
| Verzerren, Unschärfe, Licht, Kanten, Prozedural, Wiederholen, Beat, Deckkraft | weitgehend vorhanden; in Phase 2 Punkt für Punkt abgleichen | `E/` | S–M |

### Farbe (Abschnitt 8)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Belichtung, Kontrast, Lichter/Schatten, Temperatur, Dynamik, HSL, Farbräder, Kanalmixer, Verlauf, Duoton | vorhanden | `E/exposure.json`, `E/coloradjust.json`, `E/hsl.json`, `E/colorwheels.json` | – |
| Tonwerte je Kanal | teilweise: nur gesamt | `E/levels.json` | S |
| RGB-, Einzelkanal- und Luminanzkurven | fehlt | neu | M |
| LUT-Import `.cube` | fehlt | neu | M |
| Einstellungsebene | teilweise: „Copy Background“ | `C/scene.cpp` | S |
| Vorher/Nachher | fehlt in der Farbkorrektur | neu | S |

### Chroma Key und Masken (Abschnitt 9)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Einfacher Key, Luma Key, Differenzmaske, Vignette, Wischblenden | vorhanden | `E/chromakey.json`, `E/lumakey.json`, `E/differencematte.json`, `E/wipe.json` | – |
| Erweiterter Key mit 4 Farben, Spill, Maske verkleinern | teilweise: als getrennte Effekte | `E/advancedchromakey.json`, `E/spillclean.json`, `E/mattechoker.json` | M |
| Schwarz-/Weißpunkt, Schutz- und Löschmaske, Ansicht Original | fehlt | `E/advancedchromakey.json` | M |
| Track Matte Alpha | teilweise: über Mischmodi „Maske“ und „Ausschließen“ | `S/Panels/BlendingPanel.swift` | S |
| Track Matte Luma, invertiert | fehlt | `C/scene.cpp` | M |
| Gezeichnete Bezier-Masken mit Keyframes | vorhanden | `K/model/VectorPaths.kt` | – |

### Shapes, Länder, Morph (Abschnitt 10)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Formen, Stift, Freihand, Punkte bearbeiten | vorhanden, 70 Formen | `K/model/ShapeCatalog.kt`, `K/model/VectorEdit.kt`, `S/Editor/PointEditor.swift` | – |
| Spitz zulaufende Kontur, Pfad zeichnen | vorhanden als Effekt | `E/stroketaper.json`, `E/drawingprogress.json` | – |
| Strichelung | in 0.6.0: gestrichelt und gepunktet, Strich, Lücke und Versatz mit Keyframes; auf dem iPhone testen | `C/dashes.cpp`, `K/model/StrokeLine.kt` | S |
| Verbinden, abziehen, schneiden, ausschließen | in 0.6.0: ab zwei Formen, Ergebnis bearbeitbar; auf dem iPhone testen | `K/editor/CombineActions.kt`, `S/Panels/CombineSheet.swift` | M |
| Abgerundete Ecken, mehrere Punkte, Vereinfachen, Spiegeln | in 0.6.0; auf dem iPhone testen | `K/editor/PointShaping.kt`, `S/Editor/PointTools.swift` | S |
| Länder, Suche, Gruppen, Projektionen, Globus | in 0.4.0 vorgezogen: Weltkarte offline, 254 Gebiete, Suche DE/EN/TR/AR/ISO, 3 Projektionen, Ausschnitt, angetippte Länder als eigene Ebenen, Verwandeln eines Landes in ein anderes, QHD | auf dem iPhone testen; es fehlen Kontinente, Globus, Flaggen und Morph in mehreren Schritten | XL |
| Karten von MapTiler als Ebene (Zusatzwunsch) | in 0.1.1 ergänzt: Ausschnitt wählen, Ort suchen, 6 Stile inkl. eigener Karte, 1080p oder bis 4096 Pixel, eigener Schlüssel im Schlüsselbund | auf dem iPhone testen | M |
| Eigenes Aussehen mit violetten Akzenten (Zusatzwunsch) | in 0.2.0: eigene Farben, Glaskarten, neue Leisten, Kacheln und Zeichen; Liquid Glass bleibt; in 0.3.0 neuer Aufbau von Startseite und Editor | auf dem iPhone ansehen | M |
| GeoJSON-Import | fehlt | neu | M |
| Beat-Fahrt für MapTiler-Karten | in 0.7.0: Zoom heraus über 4 Beats mit Drehung, Sprung je Beat, Wackeln, Unschärfe und Blitz am Schnitt; Takt aus Markierungen, sonst aus der Musik (0.7.1), sonst BPM; Reise zwischen zwei Orten fehlt; auf dem iPhone testen | `K/editor/MapMove.kt`, `S/Map/MapScreen.swift` | M |
| Flaggen in Ländern | in 0.8.0 mit 282 Flaggen, seit 0.13.0 mit 657 (modern und historisch, Zeichen für Reiche ohne Flagge, Fragezeichen für Unbekanntes), je nach Land und Jahr vorgeschlagen, als eigene verschiebbare Ebene; Morph der Weltkarte und der Formen nimmt sie mit; Logik und Simulator getestet, auf dem iPhone offen |
| 3D-Karte mit einem Tipp | in 0.9.0: Kamera zoomt über 4 Beats heraus und dreht sich gerade, die ganze Karte kippt in die Tiefe; alles als verschiebbare Keyframes, auch für MapTiler-Karten; Takt wie bei der Beat-Fahrt; Logik getestet, Bilder mit der Engine geprüft, auf dem iPhone offen | `K/editor/MapTilt.kt`, `S/Map/MapScreen.swift` | M |
| Bereich vorrendern | in 0.10.0: Anfang und Ende mit Griffen wählen, nur diesen Teil vorrendern, in Schleife abspielen; bleibt gültig, wenn außerhalb bearbeitet wird; auf dem iPhone testen | `K/editor/PreviewArea.kt`, `K/editor/PreviewCache.kt`, `S/Editor/PreRenderSheet.swift` | S |
| Länder mit Flagge auf der MapTiler-Karte | in 0.11.0: Länder in der Kartenauswahl antippen, sie liegen an ihrer Stelle und hängen an der Karte (Beat-Fahrt, 3D-Karte, ohne Bewegung); auf dem iPhone testen | `K/editor/MapLands.kt`, `S/Map/MapLandsSheet.swift` | S |
| Gebiet wächst aus der Grenze (Morph mit Kamera, Titel, Jahr) | in 0.12.0: auf der Weltkarte mehrere Länder oder Reiche wählen, flach oder über der Satellitenkarte; auf dem iPhone testen | `K/model/LandGrowth.kt`, `K/editor/LandJourney.kt`, `K/editor/JourneyLayers.kt`, `S/Map/WorldJourney.swift` | S |
| Historische Karten | in 0.6.0: 59 Jahre (123.000 v. Chr. bis 2012), Auswahl über mehrere Jahre, Verwandlungskette; auf dem iPhone testen | `tools/build_history.py`, `K/editor/MorphActions.kt`, `S/Map/WorldScreen.swift` | M |
| Morph zwischen beliebigen Formen | in 0.6.0: auch als Kette A → B → C; Farben und offene Linien fehlen; auf dem iPhone testen | `K/editor/ShapeMorph.kt`, `K/model/MorphChain.kt` | XL |
| Text zu Shape | teilweise: Umrisse in der Engine vorhanden | `C/text.cpp:1306` | M |

### Text und Sprache (Abschnitte 11 und 12)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Schriften importieren, Abstände, Kontur, Verlauf | vorhanden | `K/fonts`, `S/Editor/TextEditor.swift` | – |
| Schatten mit eigener Deckkraft | teilweise: einer; Winkel, Abstand, Ausdehnung fehlen | `K/model/Styling.kt:82` | M |
| Mehrere Schatten | fehlt | `K/model/Styling.kt`, `C/text.cpp` | M |
| Animation je Zeichen, Wort, Zeile | vorhanden | `C/textanim.cpp`, `E/texttransform.json` | – |
| 25 Presets je Ein- und Ausgang | teilweise: rund 14 Text-Presets | `K/model/Text.kt` | M |
| Entlang Pfad, Zähler, Timecode, Physik | vorhanden | `E/textpath.json`, `E/countupdown.json`, `E/textphysics.json` | – |
| Arabisch je Zeichen, türkische Zeichen | wahrscheinlich vorhanden, keine gezielten Tests | `C/text.cpp` | M |
| TTS als Audio-Ebene | vorhanden | `S/Editor/VoiceSheet.swift`, `S/Core/Native.swift` | – |
| Untertitel mit Wortzeiten | vorhanden (Whisper) | `K/ai/Captions.kt` | – |
| Gesprochenes Wort hervorheben | fehlt | `K/ai/Captions.kt`, `C/textanim.cpp` | M |
| ElevenLabs mit eigenem Key im Schlüsselbund | fehlt | neu | M |

### KI (Abschnitt 13)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| Hintergrund entfernen, Pinselkorrektur, Video | vorhanden; Stabilität auf Gerät prüfen | `K/ai/VideoBackground.kt`, `K/ai/CutoutFix.kt`, `macos/native/subjects.mm` | – |
| Upscale | vorhanden (Real-ESRGAN über ncnn); Videodauer auf Gerät messen | `K/ai/AiEnhance.kt` | S |
| In Ebenen aufteilen, Hintergrund auffüllen, Tiefenkarte | vorhanden | `K/ai/SplitLayers.kt`, `K/ai/ObjectRemoval.kt`, `K/ai/DepthMap.kt` | – |
| Automatisch nach Tiefe anordnen (Parallax) | fehlt | neu | M |
| Modelle bei Bedarf, Prüfsumme, löschbar | vorhanden | `K/ai/AiModels.kt` | – |

### Export und IPA (Abschnitte 14 und 15)

| Funktion | Stand | Datei | Aufwand |
|---|---|---|---|
| MP4, MOV, GIF, Sequenz, Einzelbild, bis 4K, 24–60 fps | vorhanden | `K/export`, `S/Export/ExportScreen.swift` | – |
| Transparenz | teilweise: ProRes 4444, WebM VP9 | `K/export/ExportChoices.kt` | – |
| HEVC mit Alpha | fehlt | `ios/src`, `macos/native/video_ffamp.mm` | M |
| Projektdatei, XML-Import mit Liste fehlender Effekte | vorhanden | `K/library`, `K/compat` | – |
| IPA-Workflow | neu in Phase 0 | `.github/workflows/build-ipa.yml` | – |

## Lizenz

- Upstream 6.1.1 steht unter **Apache-2.0** (`LICENSE`). Versionen 5.0 bis 5.4.6 waren GPL-3.0; daraus übernehmen wir nichts gesondert.
- `NOTICE` verlangt, dass der Hinweis auf AbsentMotion in der App sichtbar bleibt. Das gilt auch nach der Umbenennung.
- LGPL-Anteile (LAME, Teile von FFamp): für eigenen Gebrauch unproblematisch. Bei Weitergabe der IPA muss der Quelltext angeboten werden.
- Hinweise auf dekompilierten Code habe ich nicht gefunden; die Beitragsregeln von Upstream verbieten ihn. Beweisen lässt sich das durch Lesen nicht.
- In Phase 1 entfernt oder ersetzt: siehe `THIRD_PARTY.md`.

## Architekturvorschlag

Grundsatz: vorhandene Architektur weiterführen. Rechenlogik ohne Oberfläche in Kotlin (auf dem JVM schnell testbar), Zeichnen in C++/SkSL, Bedienung in Swift. Neue Daten nur als zusätzliche XML-Attribute oder -Kinder; alte Projekte bleiben unverändert lesbar.

| Baustein | Aufbau |
|---|---|
| **Name** | Eine Datei `ios/App/Brand.xcconfig` mit Name und Bundle-ID. Info.plist, UTTypes, Hintergrundaufgaben und Texte (Platzhalter statt „AbsentMotion“) leiten sich beim Build davon ab. Alte Dateiendungen bleiben lesbar. |
| **Kurven** | `K/curves`: Kurve als Wert mit Zahlen, Text-Ein-/Ausgabe, Spiegeln, Umkehren. Gespeicherte Zwischenablage, damit Einfügen auch zwischen Projekten geht. Mehrfachauswahl als Menge (Ebene, Eigenschaft, Zeit) im `EditorState`; Einfügen ist ein einziger Undo-Schritt. Geschwindigkeits-Graph = Ableitung derselben Kurve. |
| **Parenting** | Attribut an der Ebene für die vererbten Eigenschaften; die vorhandene Pose-Berechnung wertet es aus. `parenthelper` bleibt für alte Projekte. |
| **Undo** | Keine Grenze. Die Szenen-Stände teilen sich unveränderte Knoten, ein Schritt kostet nur das Geänderte. |
| **Shakes** | Ein Generator in C++ mit Seed und Zeit als einziger Eingabe, dadurch identisch in Vorschau und Export. Presets sind reine JSON-Werte. Derselbe Generator liefert die Werte für „In Keyframes umwandeln“. |
| **Länder** | Natural Earth beim Entwickeln in ein kompaktes Format umwandeln (1:110m, 1:50m, 1:10m), Skript im Repo. `K/geo`: Suche, Projektionen, Einfügen als normale Vektor-Ebenen. GeoJSON nutzt denselben Weg. Datenquelle sichtbar in der App; Grenzen bleiben bearbeitbar. |
| **Globus** | Projektion auf die Kugel mit Abschneiden am Horizont in der Engine, damit Drehen per Keyframe flüssig bleibt. |
| **Morph** | `K/morph`: Konturen gleichmäßig neu abtasten, Laufrichtung angleichen, Startpunkt über kleinste Abstandssumme wählen, Teilflächen nach Lage und Größe zuordnen, überzählige aus einem Punkt wachsen oder schrumpfen lassen; optional Ankerpaare von Hand. Die Zuordnung wird einmal berechnet und gespeichert, pro Frame wird nur interpoliert. |
| **Farbe** | Kurven und LUT als Textur-Nachschlagen in SkSL; `.cube`-Datei liegt im Projektpaket. |
| **Key und Masken** | Bestehende Schritte zu einem Effekt mit Ansicht Ergebnis/Maske/Original zusammenfassen. Track Matte als Verweis auf eine Ebene mit Art und Umkehrung. |
| **Textschatten** | Liste von Schatten als XML-Kinder; der heutige einzelne Schatten wird beim Laden zum ersten Eintrag. |
| **KI** | Bei ncnn/Metal bleiben statt Core ML: RIFE, Real-ESRGAN und weitere sind dort schon eingebunden. Core ML nur, falls Messungen auf deinem Gerät zu langsam sind. |
| **ElevenLabs** | Kleiner Swift-Baustein, Key im Schlüsselbund, Zeichenzahl und Hinweis vor jedem Senden. |

## Abweichungen und Risiken

- **Core ML → ncnn/Metal** (siehe oben): weicht vom Auftrag ab, spart aber viel Neubau.
- **Neutrale Benennung:** „Twixtor“ darf nicht in der App stehen; „Flow-Zeitlupe“ ist unser Name.
- **Leistung und KI-Tempo** kann nur ein echtes iPhone zeigen. Der Simulator taugt dafür nicht.
- **Bauzeit und Kosten:** macOS-Minuten kosten in privaten Repos Guthaben (Stand der GitHub-Doku: 0,062 $ je Minute; im Free-Tarif 12 $ pro Monat enthalten, also rund 190 macOS-Minuten). In einem öffentlichen Repo sind Standard-Runner kostenlos.
- **Größe:** Die Original-IPA ist 136 MB groß. Hilfebilder (70 MB im Quelltext) und Python (12 MB) sind die ersten Kandidaten zum Verkleinern.

## Phasen

| Phase | Inhalt | Prüfstein |
|---|---|---|
| 0 | Audit, IPA-Workflow | unveränderter Fork startet als IPA auf dem iPhone |
| 1 | Rechtliche Bereinigung, Name, Transformieren, Parenting, Kurven | eine kopierte Kurve passt auf 10 Keyframes gleichzeitig |
| 2 | Shakes, Biegen, Zersplittern, 3D | Vorschau = Export |
| 3 | Shapes, Länder, Morph | Österreich → Türkei ohne Verdrehen |
| 4 | Text, Schatten, TTS | arabischer Text korrekt animiert |
| 5 | Farbe, Chroma Key, Masken | Greenscreen ohne grünen Rand |
| 6 | Flow-Zeitlupe | 20 % flüssig, Schnitte sauber |
| 7 | KI | offline, abbrechbar |
| 8 | Leistung, Fehler, Feinschliff | 60-s-Projekt in 1080p exportiert ohne Absturz |
