# WOD Box

Android-App, die CrossFit-Workouts nach vorhandenem Equipment und Zeit findet.
Kein Konto, keine Werbung, kein Tracking.

## Bauen

Benötigt JDK 17 oder neuer und das Android-SDK (Plattform 37.1).

    ./gradlew testDebugUnitTest lintDebug assembleDebug

Die Test-APK liegt danach unter `app/build/outputs/apk/debug/`. Bilder aller geprüften
Ansichten legt der Testlauf unter `app/build/screenshots/` ab.

## Neue Version veröffentlichen

1. In `CHANGELOG.md` einen Abschnitt `## 1.2.0` mit den Änderungen auf Deutsch anlegen.
2. Den Tag `v1.2.0` setzen und pushen.

Die GitHub Action testet, baut und signiert die APK und legt sie mit `update.json` in ein
Release. Installierte Apps bieten das Update innerhalb eines Tages an.

Dafür müssen in den GitHub-Secrets `KEYSTORE_BASE64` und `KEYSTORE_PASSWORD` liegen. Der
Schlüssel hat den Alias `wodbox`. Geht er verloren, sind keine Updates mehr möglich.

## Regeln

- IDs in `app/src/main/assets/wods.json` sind für immer fest. Keine ändern oder entfernen.
- Jede Änderung am Datenbankschema braucht eine Room-Migration mit Test.
- Keine Schlüssel, Screenshots oder persönlichen Daten einchecken.
