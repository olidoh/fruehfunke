# Hinweise für Claude

## Veröffentlichen (Managed Google Play, private App wie easyTDD)
- Frühfunke ist eine **private App** für die Organisation `LC049ol8fr` (oliver-dohrenbusch.de), verteilt über Intune.
- Ablauf, feste Werte und einmalige Einrichtung: `docs/Veroeffentlichung.md`.
- Neue Version: Änderungen auf `main` pushen, dann Workflow `build.yml` per REST-API starten:
  `gh api -X POST repos/olidoh/fruehfunke/actions/workflows/build.yml/dispatches -f ref=main -f 'inputs[upload]=true' -f 'inputs[track]=production' -f 'inputs[notes]=…'`
  (`gh workflow run` geht nicht, GraphQL ist gesperrt). Standard ist `production` (privat, nur Organisation).
- Lauf verfolgen über `gh api repos/olidoh/fruehfunke/actions/runs?per_page=1`, Fehler über
  `gh api repos/olidoh/fruehfunke/check-runs/<job-id>/annotations`. Ergebnis berichten: Version, Track, Release-Link.
- Niemals ändern: Paketname `de.fruehfunke.app`, `signingConfigs`, `EXPECTED_CERT_SHA256` im Workflow,
  Dateiname `.github/workflows/build.yml` (Laufnummer = versionCode).
- Niemals lesen, ausgeben oder committen: `*.jks`, Keystore-Passwort, Dienstkonto-JSON. Secrets setzt nur der Nutzer.
- Schlägt die Signaturprüfung fehl: abbrechen und melden, nichts „reparieren“.
- Neue Android-Berechtigungen: Seit Intune mit der Android Management API arbeitet (ab 2023), gibt es kein
  „Neu genehmigen“ mehr – Apps werden in Intune nur ausgewählt und synchronisiert, Updates kommen ohne weiteren Schritt.
  Den Nutzer stattdessen darauf hinweisen, dass eine Intune-Standardberechtigungsrichtlinie „Automatisch verweigern“
  neue Laufzeit-Berechtigungen (z. B. Standort) blockiert; dann in der App-Konfiguration für Frühfunke freigeben.
  Außerdem Datensicherheit in der Play Console und `pages/datenschutz/` prüfen.
- Die App nie wieder öffentlich machen wollen: private Apps lassen sich nicht in öffentliche umwandeln.
- Code: Kotlin + Jetpack Compose, Texte in der App auf Deutsch.
- Store-Eintrag (Texte, Symbol, Grafik, Screenshots) liegt in `play/` und geht per Workflow `store-eintrag.yml` zu Google Play (`inputs[hochladen]=true`), siehe `docs/Veroeffentlichung.md`.
