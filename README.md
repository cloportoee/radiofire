# RadioFire – Online-Radio für den Fire TV Stick

Schlanker, eleganter Radio-Player für Fire TV / Android TV (Kotlin, Jetpack Compose for TV, Media3).

## Funktionen
- **Favoriten** – mehrere benannte Listen; Sender als Logo-Icons im iOS-Stil.
  OK = abspielen, lange OK drücken = Optionen (verschieben, entfernen, Mediathek, andere Liste).
  Lange OK auf einem Listennamen = umbenennen/löschen.
- **Entdecken** – ~50.000 Sender aus dem offenen Verzeichnis radio-browser.info:
  Top-Sender des eigenen Landes, weltweit, Genres und Suche. `+` legt den Sender in eine Liste.
- **Läuft gerade** – Cover (automatisch zum Titel gesucht), Titel, Künstler, Album, Jahr,
  ICY-Daten des Streams (Name, Genre, URL), Codec, Bitrate, Abtastrate, Kanäle, zuletzt gespielte Titel
  und ein echter Spektrum-Equalizer (FFT auf dem dekodierten Audio).
  Nach 45 s ohne Eingabe erscheint diese Ansicht automatisch (Bildschirmschoner-Ersatz).
- **Mediathek** – Sendungen/Podcasts des Senders (Apple-Podcast-Verzeichnis + RSS-Feeds), mit Folgenliste,
  Fortschritt und ±30 s Spulen.
- Fernbedienung: ⏯ Play/Pause, ⏩/⏪ nächster/vorheriger Sender der Liste (in der Mediathek: ±30 s).
  Wiedergabe läuft im Hintergrund weiter (MediaSession).

## Download
Fertige APK: [Releases](https://github.com/cloportoee/radiofire/releases/latest) → `radiofire-v1.x.apk`

Ab v1.1 prüft die App selbst auf neue Versionen (beim Start, max. alle 6 h, oder über die Versionszeile unten rechts) und installiert sie – die Favoriten bleiben erhalten.

## Bauen
```
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew assembleRelease     # -> app/build/outputs/apk/release/app-release.apk
```

## Auf den FireStick bringen
1. FireStick: Einstellungen → Mein Fire TV → Entwickleroptionen → **ADB-Debugging** an
   (Entwickleroptionen erscheinen nach 7× Klick auf „Info → Fire TV Stick“).
2. IP-Adresse: Einstellungen → Mein Fire TV → Info → Netzwerk.
3. Am Mac:
   ```
   adb connect <IP>:5555        # am TV die Abfrage bestätigen
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
