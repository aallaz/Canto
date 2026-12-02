# Canto : notes pour le développement

App Android (Kotlin, Jetpack Compose) qui transforme un vieux smartphone (Lenovo K6, LineageOS, Android 11)
en boîte à histoires pour enfant, en mode kiosque. Fonctionnalités : README.md. Reste à faire : TODO.md.

## Règles de travail
- Tout en français : réponses, commits, README, TODO ; pas d'icônes ni d'emojis dans le README.
- Ne commiter et pousser que si l'utilisateur le demande (« push », « envoie ») : chaque push sur `main`
  compile l'APK et la boîte se met à jour seule.
- Interface : l'utilisateur veut des réglages simples (cases à cocher, peu de texte d'explication).

## Où en est le projet
- Code : `app/src/main/java/com/example/canto/` (MainActivity = logique, CantoUi/StatusBar = interface,
  AppSettings = préférences, Theme = palettes, Kiosk = mode propriétaire,
  WifiTransferServer + `app/src/main/assets/upload.html` = page web :8080).
- Branche : `main` (l'ancienne branche `claude/quirky-hopper-rmgu3f` y a été fusionnée le 2026-11-28).
- Dépôt GitHub `aallaz/Canto`, remote HTTPS ; le compte GitHub à utiliser est **aallaz**
  (pas full-blood, le compte de la clé SSH par défaut, qui n'a pas le droit de pousser).

## État au 2026-11-28
- Dernière version publiée : commit `f1a9391` (changer la pochette depuis la fiche web).
- **Non commité** : extensions d'image en majuscules (cover.PNG) acceptées (`upload.html`, `MainActivity.kt`,
  `WifiTransferServer.kt`), README mis à jour. Compile en local, non testé sur l'appareil.
- Canto est propriétaire de l'appareil (vérifié par ADB le 2026-11-28, version 0.1.34 à ce moment-là).
- À valider sur l'appareil : réglages sur une page (options parent cachées, cadenas), coupure du Wi-Fi
  après 10 min, « Reprendre / Recommencer », pochette changée depuis la page web, fichiers .m4b.

## Prochaine étape
- Proposer de commiter et pousser les changements en attente (majuscules + README).
- Demander les retours du test sur la boîte (liste ci-dessus), puis reprendre les cases non cochées du TODO
  (bug déconnexion Wi-Fi, retour fiable vers Canto depuis Android).

## Compiler et vérifier
- En local : SDK dans `~/Android/Sdk` (local.properties) ; `./gradlew -q :app:compileDebugKotlin`.
  Pas de tests automatiques. `node` absent : le JavaScript de `upload.html` n'est pas vérifiable ici.
- On ne peut pas installer un build local sur la boîte (signature différente) : passer par un push.
- Chaque push publie l'APK et `version.json` dans la release `apk-latest` (`gh run list -R aallaz/Canto -L 1`).
  La boîte vérifie toutes les 6 h (Wi-Fi allumé) ou via Réglages > Mise à jour.
- `[skip ci]` dans le message de commit pour pousser sans compiler.
- APK signé via les secrets GitHub `CANTO_KEYSTORE_*` : ne jamais créer ni committer de clé.
- Avant chaque push : `git config core.hooksPath .githooks` (hook `pre-push` → `scripts/check-secrets.sh`).

## Appareil (ADB)
- `~/Android/Sdk/platform-tools/adb devices` ; propriétaire :
  `adb shell dumpsys device_policy | grep -A3 "Device Owner"` (pas de `dpm list-owners` sur Android 11).
- Plantage : `adb logcat -d -b crash`.
- Ne jamais modifier la liste des apps autorisées en mode verrouillé pendant que l'app est verrouillée
  (cause d'un plantage au lancement, corrigé en 0.1.14).
