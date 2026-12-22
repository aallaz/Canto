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

## État au 2026-12-22
- Dernière version poussée : icône de charge visible, transfert web arrêté après 10 min sans requête,
  limite de volume sur toutes les sorties (Bluetooth compris) avec casque jack prioritaire, en-tête des
  réglages fixe, menu principal sans barre du haut (toucher le fond ramène au lecteur).
- Batterie (mesure ADB du 2026-12-22) : Canto ne consomme presque rien ; la boîte n'a pas de SIM et la radio
  mobile cherche du réseau en permanence (~1 %/h au repos). Batterie usée (1554 mAh pleine sur 3000).
- Mode avion essayé puis annulé : en mode avion, Android 11 refuse à Canto (même propriétaire) de changer le
  Wi-Fi, et `airplane_mode_radios=cell` laisse le service Wi-Fi bloqué (`mAirplaneModeOn true` dans
  `dumpsys wifi`) jusqu'au redémarrage. `cell_on=0` n'éteint pas la radio. Mode avion désactivé, réglages
  d'origine remis.
- Le statut de propriétaire a été perdu le 2026-12-22 (sans doute le bouton « RETIRER KIOSQUE ») et remis par
  `adb shell dpm set-device-owner com.example.canto/.CantoAdminReceiver` (aucun compte sur la boîte).
- À valider sur l'appareil : voir la dernière case du TODO.

## Prochaine étape
- Demander les retours du test sur la boîte et remesurer l'autonomie au repos, puis reprendre les cases non cochées du TODO
  (bug déconnexion Wi-Fi, retour fiable vers Canto depuis Android).
- Avant un push, relire le TODO pour vérifier qu'aucune case ne doit être traitée avant.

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
- USB : l'ordinateur ne voit pas la boîte (câble ?). ADB sans fil : Options développeurs > Débogage sans fil,
  `adb pair IP:PORT CODE` (adresse de la boîte, pas celle du PC 192.168.1.25), puis `adb mdns services` donne
  le port de `adb connect`. La veille de Canto coupe le Wi-Fi et donc le débogage sans fil : garder l'écran actif.
- `~/Android/Sdk/platform-tools/adb devices` ; propriétaire :
  `adb shell dumpsys device_policy | grep -A3 "Device Owner"` (pas de `dpm list-owners` sur Android 11).
- Plantage : `adb logcat -d -b crash`.
- Ne jamais modifier la liste des apps autorisées en mode verrouillé pendant que l'app est verrouillée
  (cause d'un plantage au lancement, corrigé en 0.1.14).
