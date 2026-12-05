# HandyLauncher

Minimalistischer Android-Launcher ohne App-Icons, gebaut mit Kotlin und Jetpack Compose (getestet auf einem Pixel 7a).

## Konzept

- **Homescreen:** Uhrzeit und Datum oben, darunter 4 große Text-Knöpfe in einem 2×2-Raster.
- **Knöpfe** funktionieren wie ein Dateisystem: Ein Knopf startet entweder eine App oder öffnet einen Ordner mit wiederum 4 Knöpfen.
- **Kurz tippen** führt den Knopf aus, **lange drücken** öffnet die Konfiguration (alphabetische App-Liste links, rechts „ORDNER“ und darunter das rote „LÖSCHEN“ mit Sicherheitsabfrage).
- In Unterordnern gibt es unten einen **ZURÜCK**-Knopf. Auf dem Homescreen sitzt an dieser Stelle der Knopf **APP-LISTE**: Er öffnet eine alphabetische Liste aller Apps (mit ZURÜCK unten) für selten genutzte Apps, die keinen eigenen Knopf brauchen.
- **Tippen auf Uhrzeit/Datum** öffnet die versteckten Einstellungen: Schriftgrößen, Font (alle Systemschriften des Handys) sowie Schrift-, Füll- und Randfarbe pro Knopf-Typ (App, Ordner, leer, Zurück).
- **Wisch nach unten** im oberen Bereich öffnet das Android-Schnellmenü.

## Bauen und installieren

Voraussetzungen: Android Studio (bzw. Android SDK) und ein per USB-Debugging verbundenes Gerät.

```bash
./gradlew installDebug
```

Danach auf dem Handy unter *Einstellungen → Apps → Standard-Apps → Startbildschirm-App* „HandyLauncher“ auswählen.
