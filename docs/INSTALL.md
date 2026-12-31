# GeoMotion auf iPhone oder iPad installieren

Du brauchst: iPhone/iPad mit iOS/iPadOS 17 oder neuer, eine Apple-ID (kostenlos genügt), für den ersten Schritt einen Computer und ein Kabel. Die IPA ist nicht signiert. Das übernimmt eines der Programme unten mit deiner Apple-ID.

Tipp: Lege dafür eine zweite Apple-ID an. Diese Programme sind nicht von Apple, und du gibst dort deine Zugangsdaten ein.

## 1. IPA herunterladen

Auf GitHub im Repo rechts **Releases › GeoMotion** öffnen und `GeoMotion.ipa` laden. Dort liegt immer nur die neueste Version. Ihre Nummer steht in der App unter **Einstellungen**.

## 2. Installieren (ein Weg genügt)

### Sideloadly – am einfachsten für den ersten Test

1. Auf dem Windows-PC [Sideloadly](https://sideloadly.io) installieren. Zusätzlich iTunes und iCloud von der Apple-Website, nicht aus dem Microsoft Store.
2. iPhone per Kabel verbinden, entsperren, **Vertrauen** tippen.
3. IPA in das Fenster ziehen, Apple-ID eintragen, **Start**.

### SideStore – danach ohne Computer erneuern

1. Nach der Anleitung auf [sidestore.io](https://sidestore.io) einrichten (einmalig mit Computer).
2. IPA in die Dateien-App legen, in SideStore **My Apps › +** und die IPA wählen.

### AltStore Classic

1. [AltServer](https://altstore.io) auf dem Computer und damit AltStore auf dem iPhone installieren.
2. In AltStore **My Apps › +** und die IPA wählen.

Diese Programme müssen nach großen iOS-Updates oft erst angepasst werden. Prüfe vor einem Update auf der jeweiligen Website, ob deine iOS-Version unterstützt wird.

## 3. Freischalten

1. **Einstellungen › Datenschutz & Sicherheit › Entwicklermodus** einschalten, iPhone neu starten, bestätigen. Der Punkt erscheint erst nach der ersten Installation.
2. **Einstellungen › Allgemein › VPN & Geräteverwaltung**, deine Apple-ID antippen, **Vertrauen**.

## 4. Nach 7 Tagen erneuern

Mit kostenloser Apple-ID startet die App nach 7 Tagen nicht mehr, bis sie neu signiert ist. **Deine Projekte bleiben erhalten, solange du die App nicht löschst.**

- Sideloadly: dieselbe IPA mit derselben Apple-ID erneut installieren.
- SideStore: **Refresh All** in der App.
- AltStore: **Refresh All**, während AltServer im selben WLAN läuft.

Kostenlose Apple-IDs erlauben höchstens 3 solche Apps gleichzeitig; SideStore oder AltStore zählt mit.

## Wenn etwas nicht klappt

| Meldung | Lösung |
|---|---|
| „Nicht vertrauenswürdiger Entwickler“ | Schritt 3, Punkt 2 |
| App schließt sich sofort oder „nicht mehr verfügbar“ | Signatur abgelaufen, siehe Schritt 4 |
| „Maximum number of apps“ | eine andere so installierte App löschen |
| App stürzt beim Start ab, Signatur ist frisch | **Einstellungen › Datenschutz & Sicherheit › Analyse & Verbesserungen › Analysedaten**, neuesten Eintrag mit dem App-Namen teilen |

## Umstieg von der ersten Testversion

Die erste Testversion (6.1.1) hieß auf dem iPhone noch AbsentMotion. Ab 0.1.0 hat GeoMotion eine eigene Kennung und erscheint deshalb als **zweite App**. Projekte wandern nicht von allein mit: in der alten App unter **Einstellungen** eine Sicherung erstellen, in GeoMotion wiederherstellen, prüfen und erst dann die alte App löschen.

Deinstallieren löscht auch die Projekte. Vorher in der App exportieren oder sichern.
