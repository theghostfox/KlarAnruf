# Telefon (KlarAnruf v2.3.1) – Pixel-Standard-Telefon-App mit Audio-Zwang

Nachbau der aktuellen **Google-Telefon-App (Material 3 Expressive)** für Pixel-Smartphones (Android 11–17 / Pixel 10a) – ergänzt um die automatische Audio-Erzwingung auf **Ohrmuschel** oder **Telefonlautsprecher** statt Bluetooth.

## Aufbau (1:1 wie Google Telefon auf Pixel)

- **Vertrautes App-Symbol & Name:** Erscheint im Launcher als **Telefon** mit dem gewohnten blauen Hörer-Symbol und übernimmt automatisch die Pixel-Systemfarben (*Material You / Dynamic Color*).
- **Start-Tab:** Favoriten-Karussell mit echten Kontaktfotos ganz oben (in den Einstellungen abschaltbar), gefüllte Filter-Chips (*Alle*, *Verpasst*, *Kontakte*) und gruppierter Anrufverlauf (*Heute*, *Gestern*, *Älter*) in abgerundeten Material-3-Expressive-Karten.
- **Tastenfeld-Tab:** T9-Kontaktsuche oben und das gewohnte abgerundete Tastenfeld unten. Langer Druck auf **1** ruft die Mailbox an.
- **Nummern blockieren:** Eintrag im Anrufverlauf antippen → **Blockieren**; verwalten unter `≡ -> Einstellungen -> Blockierte Nummern`.
- **Suchleiste & Menü (`≡`):** Oben die gewohnte Pill-Suchleiste „Kontakte suchen“ inkl. Seitenmenü für **Kontakte**, **Anrufverlauf löschen** und **Einstellungen**.
- **Anrufbildschirm:**
  - Eingehende Anrufe mit großem Kontaktfoto im rotierenden Material-3-Expressive-Rahmen sowie wahlweise **Horizontal wischen** (Pixel-Standard) oder **Einmal tippen** (große Tasten).
  - Eingehende Anrufe lassen sich **mit einer kurzen SMS ablehnen**.
  - **Dual-SIM:** Ist in Android „jedes Mal fragen“ eingestellt, erscheint vor dem Wählen die SIM-Auswahl.
  - Laufende Gespräche mit Gesprächsdauer ganz oben, 4 abgerundeten Bedienflächen (*Tastenfeld*, *Stumm*, *Lautsprecher*, *Mehr*) und der breiten roten **Auflegen**-Taste.
- **Unsichtbarer Bluetooth-Schutz im Hintergrund:** Alle Zusatz-Einstellungen sitzen sauber unter `≡ -> Einstellungen -> Audioausgabe bei Anrufen`, sodass im Alltag nichts ablenkt oder versehentlich verstellt wird.

## Einrichtung auf dem Pixel 10a

1. Fertige APK (`KlarAnruf-v2.3.0.apk`) aus **GitHub Releases** installieren.
2. App **Telefon** öffnen -> als **Standard-Telefon-App** festlegen und Berechtigungen erlauben.
3. Optional über `≡ -> Einstellungen` prüfen:
   - **Audioausgabe:** *Immer Ohrmuschel erzwingen* (standardmäßig aktiv) oder *Immer Telefonlautsprecher erzwingen*.
   - **Geste für eingehende Anrufe:** *Horizontal wischen* oder *Einmal tippen* (sehr gut für ältere Nutzer).
   - **Kontakte-Tab in unterer Leiste:** Bei Bedarf zuschalten.
4. Sobald Standard-Rolle und Berechtigungen erteilt sind, verschwindet das Einrichtungs-Banner komplett.
