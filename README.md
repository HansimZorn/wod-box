# WOD Box

Android-App, die CrossFit-Workouts nach vorhandenem Equipment und Zeit findet.
Kein Konto, keine Werbung, kein Tracking.

## Bauen

Benötigt JDK 17 oder neuer und das Android-SDK (Plattform 37.1).

    ./gradlew testDebugUnitTest lintDebug assembleDebug

Die Test-APK liegt danach unter `app/build/outputs/apk/debug/`. Bilder aller geprüften
Ansichten legt der Testlauf unter `app/build/screenshots/` ab.

## Regeln

- IDs in `app/src/main/assets/wods.json` sind für immer fest. Keine ändern oder entfernen.
- Keine Schlüssel, Screenshots oder persönlichen Daten einchecken.
