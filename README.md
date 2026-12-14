# KlarAnruf – Android-Telefon-App mit automatischer Audio-Erzwingung

**KlarAnruf** ist eine vollständige Standard-Telefon-App (`RoleManager.ROLE_DIALER`) in **Kotlin & Jetpack Compose (Material 3)** für Android 11 bis Android 17 (optimiert für Google Pixel / Android 14–17).

Kernfunktion: **Automatisches Erzwingen der Anruf-Audioausgabe auf Ohrmuschel oder Telefonlautsprecher statt Bluetooth** – ohne Root und ohne Shizuku.

---

## Funktionen

- **Vollwertiger Dialer-Ersatz:**
  - Wähltastatur mit T9-Kontaktsuche, `+` per langem Druck auf `0` und optionalen DTMF-Tönen.
  - Anrufliste mit Filtern (*Alle*, *Verpasst*, *Eingehend*, *Ausgehend*), Rückruf und Löschen.
  - Kontakte-Tab mit Suche und Favoriten-Schnellzugriff.
  - Vollbild-Anrufbildschirm über dem Sperrbildschirm (`InCallActivity`) inkl. Annäherungssensor, Stumm, Halten, Zweitanruf-Wechsel und In-Call-Tastenfeld.
  - Native Android-`CallStyle`-Benachrichtigungen für eingehende und laufende Gespräche.
- **Audio-Erzwingung (Ohrmuschel / Lautsprecher statt Bluetooth):**
  - Drei Modi: **Systemstandard**, **Immer Ohrmuschel erzwingen**, **Immer Lautsprecher erzwingen**.
  - Nutzt auf Android 14+ die moderne `InCallService.requestCallEndpointChange()`-API (mit Fallback für Android 11–13).
  - Mehrfach-Nachprüfung direkt nach Verbindungsaufbau fängt verzögerte Bluetooth-HFP-Umschaltungen (z. B. Autoradio / Kopfhörer) zuverlässig ab.
  - Feineinstellungen: Bluetooth-Neuverbindungen abfangen, manuellen Wechsel im Gespräch erlauben, Kabel-Headsets optional beibehalten.
  - Direkt-Button **„Direkt mit Lautsprecher annehmen“** bei eingehenden Anrufen.
- **Notruf-Sicherheit:** Notrufe (`110` / `112`) werden über `TelecomManager.placeCall()` ausgelöst und von Android automatisch sicher an den vorinstallierten System-Dialer übergeben.

---

## Einrichtung auf dem Pixel (z. B. Pixel 10a)

1. Die fertige APK aus **GitHub Releases** herunterladen und installieren.
2. **KlarAnruf** öffnen und oben auf das Banner (oder im Tab **Audio**) tippen -> **Als Standard-Telefon-App festlegen**.
3. Die Berechtigungen für Telefon, Kontakte, Anrufliste und Benachrichtigungen bestätigen.
4. Gewünschten Audio-Modus wählen (*Immer Ohrmuschel erzwingen* ist standardmäßig vorgewählt).

---

## Automatischer APK-Bau über GitHub Actions

Der Workflow `.github/workflows/build-apk.yml` baut bei jedem Push auf `main` sowie bei jedem Release-Tag (`v*`) automatisch eine signierte Release-APK (`KlarAnruf-vX.Y.Z.apk`) und hängt sie bei Tags direkt an das GitHub Release an.

### Optionale dauerhafte Signatur (für nahtlose Updates ohne Neuinstallation)

Ohne Secrets erstellt der Workflow automatisch einen temporären Signierschlüssel, sodass der erste Build sofort funktioniert. Wenn du spätere Updates ohne Deinstallation drüberinstallieren willst, hinterlege einmalig unter **Settings -> Secrets and variables -> Actions** diese 4 Repository-Secrets:

| Secret | Beschreibung |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-codierte `.jks`-Keystore-Datei |
| `KEYSTORE_PASSWORD` | Keystore-Passwort |
| `KEY_ALIAS` | Alias des Schlüssels |
| `KEY_PASSWORD` | Schlüssel-Passwort |
