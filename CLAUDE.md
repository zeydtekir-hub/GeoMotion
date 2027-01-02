# GeoMotion

Fork von AbsentMotion 6.1.1 (Commit `fc2979a24`, Apache-2.0): Motion-Graphics- und Video-Editor für iPhone und iPad (iOS 17+), Auslieferung als unsignierte IPA. Mit dem Nutzer Deutsch sprechen. Auftrag und Stand je Funktion: `docs/AUDIT.md`.

## Arbeitsweise

- Phasen 0–8 nacheinander (Liste in `docs/AUDIT.md`). Nach jeder Phase: Tests ausführen, IPA bauen, committen, kurz berichten und **auf das OK des Nutzers warten**.
- Aktueller Stand: Phase 0 bestätigt. Phase 1 als IPA 0.1.0 gebaut, 32 iPhone-Tests grün; offen ist der Test auf dem iPhone. Phase 2 erst nach dem OK des Nutzers. Dazwischen auf Wunsch: Karten von MapTiler (0.1.1, `ios/App/AbsentMotion/Map`) und eigenes violettes Aussehen (0.2.0) mit neuem Aufbau (0.3.0), Weltkarte mit Ländern in QHD (0.4.0), bessere Vektor-Werkzeuge (0.5.0, nicht einzeln erschienen), historische Karten (0.6.0), Beat-Fahrt für MapTiler-Karten (0.7.0, seit 0.7.1 von selbst auf den Beats der Musik), Flaggen in Ländern (0.8.0), 3D-Karte mit einem Tipp (0.9.0), Bereich vorrendern (0.10.0), Länder mit Flagge auf der MapTiler-Karte (0.11.0), Gebiete wachsen aus der Grenze (0.12.0), Flaggen und Zeichen für historische Reiche (0.13.0).
- Nichts neu bauen, was schon gut funktioniert.
- Der Nutzer hat keinen Mac und kein Xcode: nie Anweisungen dafür geben. Build-Fehler selbst im Log lesen und beheben.
- Eine einzige App und IPA mit allen Funktionen, keine Varianten. Bundle-ID nie ändern.

## Architektur

| Teil | Ort | Aufgabe |
|---|---|---|
| Oberfläche | `ios/App/AbsentMotion` | SwiftUI/UIKit: `Editor`, `Panels`, `Effects`, `Export`, `Home` |
| Logik | `shared/kotlin/app/absentmotion` | Projektmodell, Keyframes, Aktionen, Export, KI-Abläufe; Kotlin/Native → `AmApp.framework` |
| iOS-Anbindung | `ios/src`, `ios/logic/*.txt`, `ios/shared_logic.py` | Ersatz für Java-/Android-APIs; bestimmt, welche Logik aus Dateien mit Compose-Oberfläche übernommen wird |
| Engine | `shared/cpp`, `macos/native`, `ios/native` | C++20 auf Skia (Ganesh/Metal), ncnn, whisper.cpp → `AmEngine.framework` |
| Effekte | `shared/assets/effects/*.json` | Regler und SkSL-Shader je Effekt; aufwendige Effekte zusätzlich als Durchgang in `shared/cpp` |
| Texte | `shared/res/values*/strings.xml` | Lokalisierung |

- Vorschau und Export nutzen **dieselbe Engine**. Nie einen zweiten Renderer einführen.
- Projekt = Szenen-XML in unveränderlichen `XmlNode`s. Unbekannte Knoten und Attribute überleben Laden und Speichern. Undo speichert Szenen-Stände (`editor/EditorState.kt`).
- `android`, `pc`, `linux`, `macos`, `windows` bleiben wegen der Tests und gemeinsamer Quellen im Repo; ausgeliefert wird nur iOS.

- Name, Bundle-ID und Version stehen nur in `ios/App/Brand.xcconfig`; in Texten setzt `Strings.kt` bzw. `ios/brand_help.py` den Namen ein, im Code `BuildConfig.APP_NAME`. Icon: `python3 ios/icon.py`. Versionshinweise: `ios/whats-new/<Version>.md`.
- Aussehen: Farben in `ui/theme/Am.kt` (Violett, die Kennung `AbsentMotion` bleibt wegen gespeicherter Einstellungen), Glas, Karten und Kacheln in `Core/Motion.swift` (`glass`, `homeCard`, `tileFace`). Bilder der Bildschirme aus dem Simulator: Artefakt `look` jedes Builds, klein auch als `LOOK`-Zeilen im Log (`ios/App/Tests/LookTests.swift`).
- Vererbung vom Elternteil: Attribute `inherit` und `inheritOpacityFrom`. Kotlin (`editor/ParentInheritance.kt`, `StructureActions.kt`) und C++ (`inheritance.cpp`, `styles.cpp`, `motion.cpp`) rechnen doppelt und müssen gleich bleiben.
- Weltkarte: Daten `shared/assets/geo` (erzeugt von `tools/build_countries.py`), Projektionen und Umrisse `model/WorldAtlas.kt`, Ebenen `editor/WorldActions.kt`, Verwandeln `model/PathMorph.kt` und `editor/MorphActions.kt`, Oberfläche `ios/App/AbsentMotion/Map/World*.swift`. Jeder Punkt trägt seine Wichtigkeit, damit gemeinsame Grenzen in jeder Genauigkeit zusammenpassen.
- Historische Karten: `shared/assets/geo/history/<Jahr>.bin/.tsv` (erzeugt von `tools/build_history.py`, Namen in `tools/history_names.tsv`, GPL-3.0). Jahr 0 = heute. Gebiete überlappen sich, deshalb füllt die Weltebene dort mit `nonzero`.
- Flaggen: `shared/assets/geo/flags` (erzeugt von `tools/build_flags.py`: Liste, Bilder, Regeln Name/Jahr → Flagge). Eine Flagge ist eine Bildebene mit `clippingMask`, `parent` = Land und `flag="true"` (`editor/FlagActions.kt`); beim Morph wandert sie mit und blendet in die nächste über. Oberfläche `Map/FlagSheet.swift`. Recherchierte historische Flaggen mit Quelle, Lizenz, Art (`flag`, `banner`, `emblem`) und Jahren stehen in `tools/history_flags.json`, eigene Zeichnungen in `tools/flags`; nur gemeinfrei, CC0 oder selbst gezeichnet. Ohne Regel zeigt ein Gebiet das graue Fragezeichen (`unknown`), mit `none` nichts. Flagge des Deutschen Reichs 1933–1945 bewusst nicht enthalten.
- Beat-Fahrt: `editor/MapMove.kt` (Nullobjekt „Kartenkamera“, daran weite Karte und Nahaufnahme; Maße und Reichweite nur dort), Ausschnitte in `MapScreen.stages`.
- 3D-Karte: `editor/MapTilt.kt` legt Keyframes auf die Kamera (herauszoomen auf den Beats, Drehung) und darüber eine Einstellungsebene (`map3d="tilt"`) mit `absent.backdrop` und `absent.flip`; Maße nur dort. Die gekippte Fläche muss das Bild füllen, sonst schaut die flache Karte hervor (`MapTiltTest`). Oberfläche: Kachel bei Kamera, Formen und Bildern sowie Auswahl in `MapScreen`.
- Länder auf der MapTiler-Karte: `editor/MapLands.kt` rechnet den Kartenausschnitt in einen Mercator-`WorldFrame` um; jedes Land hat die weite Karte als `parent`, die Flagge das Land. Auswahl `Map/MapLandsSheet.swift`.
- Gebiet wächst: `editor/LandJourney.kt` (Ausschnitte, Kartenbilder, Zeiten; jeder Morph ist auf seinem Beat am schnellsten und geht ohne Pause in den nächsten über) und `editor/JourneyLayers.kt` (Ebenen) für Weltkarte und Satellitenkarte. Je Übergang ein Bild aus `model/LandGrowth.kt` (Rot = vorher, Grün = nachher, Blau = Zeitpunkt), gezeichnet vom Effekt `landgrowth` (`internal`, nicht im Effekt-Menü); in den Pausen Vektorflächen. Einfarbige Flaggen: Grundfarbe in `geo/flags/grounds.tsv`, Wappen in `geo/flags/emblems`. Oberfläche `Map/WorldJourney.swift`.
- Vorrendern: `editor/PreviewCache.kt`; der gewählte Bereich steht in `editor/PreviewArea.kt` (nicht im Projekt, getrennt von den Exportmarken) und wird beim Abspielen wiederholt. Änderungen außerhalb des Bereichs lassen ihn gültig (`PreviewCache.keep`). Oberfläche `Editor/PreRenderSheet.swift`.
- Eine Kurve steht am **späteren** Keyframe. Kurven: `model/CurveText.kt`, `model/CurveSpeed.kt`, `editor/CurveClipboard.kt`, `editor/KeyChoice.kt`.

## Befehle

```sh
git submodule update --init                          # FFamp, ncnn, whisper.cpp
python3 tools/test_ipa_check.py                      # Tests der IPA-Prüfung
python3 tools/ipa_check.py <datei.ipa>               # IPA prüfen
```

Nur auf einem Mac mit Xcode 26.6 (so baut auch GitHub; die Macs mit Xcode 27 sind dort oft stundenlang belegt), JDK 21, Ninja und CMake:

```sh
tools/build_skia_ios.sh iphonesimulator              # oder iphoneos
AM_SKIA_LIBS=$PWD/third_party/skia/out/ios-iphonesimulator ios/build.sh iphonesimulator Debug
AM_UNSIGNED=1 AM_SKIA_LIBS=$PWD/third_party/skia/out/ios-iphoneos ios/build.sh iphoneos Release
xcodebuild test -project ios/App/AbsentMotion.xcodeproj -scheme AbsentMotion -configuration Debug \
  -only-testing:AbsentMotionTests -destination "id=<Simulator>" -derivedDataPath ios/build/DerivedData \
  AM_NATIVE_OUT=$PWD/ios/build/native
```

Gebaut wird nur mit `.github/workflows/build-ipa.yml` im öffentlichen Repo (dort sind Standard-Runner kostenlos): von Hand oder bei Push auf `main`. Ergebnis ist genau eine Datei, `GeoMotion.ipa` im Release `ipa`; jeder Build ersetzt sie. Im privaten Repo keine Mac-Builds starten: sie kosten Guthaben, und der Nutzer will kein Geld ausgeben.

JVM-Tests der Logik (`android/src/test`, `pc/src/test`): siehe `docs/BUILD.md`.

## Regeln

- Kleine, verständliche Dateien. Keine Platzhalter, keine Fake-Knöpfe, keine auskommentierten Reste. Der Quelltext von Upstream enthält keine Kommentare; so bleibt es.
- Jeder neue Effekt: Regler mit sinnvollen Grenzen, Vorschaubild, Lokalisierung (Deutsch, Englisch), Bildvergleichstest.
- Unit-Tests für Bezier-Kurven, Parenting-Matrizen, Morph, Speichern/Laden, Undo.
- Dateiformate nur mit Migration ändern; alte Projekte müssen sich öffnen lassen.
- Rendering, Analyse und KI nie auf dem Main Thread. Lange Aufgaben zeigen Fortschritt und sind abbrechbar. Frames streamen, nie ein ganzes Video in den RAM.
- iOS 17 ist Minimum; neuere APIs nur mit `#available` und Fallback. Nur Funktionen, die mit kostenloser Apple-ID laufen: keine besonderen Entitlements.
- Offline, ohne Konto, Werbung, Tracking, Wasserzeichen.
- Von Swift erwartete Kotlin-Funktionen: `@Throws(Exception::class) suspend fun x() = fromSwift { … }`.
- Nie behaupten, etwas funktioniere, wenn es nicht getestet ist. Klar sagen, was nur der Nutzer auf dem iPhone testen kann, mit kurzer Checkliste.
- Ist etwas auf iOS nicht möglich oder zu langsam: sagen und Alternative vorschlagen.

## Recht

- Kein Code, keine Icons, Vorschaubilder, Presets oder Markennamen aus Alight Motion, Twixtor oder anderen geschlossenen Apps. Nichts dekompilieren.
- `LICENSE`, `NOTICE` und `THIRD_PARTY_NOTICES.md` behalten; der Hinweis aus `NOTICE` muss in der App sichtbar bleiben. Änderungen kennzeichnen.
- Jede neue Bibliothek, jedes Modell und jeder Datensatz kommt mit Lizenz in `THIRD_PARTY.md`. Unklare Lizenz = nicht verwenden.
- Keine Zertifikate, Passwörter oder API-Keys im Repo. Nutzer-Keys nur im iOS-Schlüsselbund.
