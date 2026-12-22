# Canto, boîte à histoires

Une application Android conçue spécifiquement pour transformer un vieux smartphone (ex: Lenovo K6 sous LineageOS) en une boîte à histoires hors-ligne pour enfant.

L'application sert également de launcher pour verrouiller l'appareil et empêcher la navigation dans les paramètres Android.

## Fonctionnalités
- Navigation en deux niveaux : un menu principal (deux tuiles centrées, Histoires et Musique), puis les tuiles de la rubrique choisie (retour au menu par glissement vers la droite). On passe de l'un à l'autre en touchant les tuiles ou en glissant le doigt (vers la gauche : menu principal > rubrique > lecteur de l'histoire en cours ; vers la droite : retour), avec une transition animée.
- Menu principal sans barre du haut : toucher le fond (hors des tuiles Histoires et Musique) ramène au lecteur si une écoute est en cours.
- Barre d'état sur le lecteur : batterie (au toucher, le pourcentage remplace l'icône pendant 3 s ; en charge, jauge verte et éclair), soleil/lune pour passer du mode clair au mode sombre, Wi-Fi (coloré pendant un transfert), enceinte Bluetooth, barre de volume centrée, mise à jour disponible.
- Mode clair multicolore ou mode sombre uni bleu-vert foncé, où les pochettes s'affichent en bichromie bleu et blanc. Le fond reste toujours sombre.
- Écran noir pendant la lecture : automatiquement après un délai sans toucher (2 min par défaut, de 10 s à 10 min dans les réglages), assombrit l'écran en fondu et met le rétroéclairage au minimum ; la lecture continue et un toucher n'importe où rallume l'écran.
- Interface enfant avec une grille de grandes tuiles encadrées, thème sombre pour économiser l'écran.
- Lecteur simplifié avec pochette, piste en cours et boutons précédent / suivant (couleur de la tuile Musique), lecture / pause, maison (retour au menu principal). Appui long sur précédent / suivant : recul / avance rapide dans la piste. Toucher le compteur en bas à droite fait défiler : numéro de piste (3 / 12), temps écoulé de la piste, temps écoulé de tout l'album, temps restant jusqu'à la fin ; le choix est mémorisé. Après un redémarrage du téléphone, la dernière histoire est rechargée en pause, à la même piste et à la même seconde (position mémorisée toutes les 10 s). Musique seulement : lecture aléatoire et répétition de l'album, réglables dans Réglages > Lecture et minuterie. Les pistes s'enchaînent sans blanc (la suivante est préparée pendant la lecture). Revenir aux tuiles n'arrête pas la lecture : la tuile en cours est encadrée en jaune, la toucher rouvre le lecteur là où il en était (une histoire terminée repart du début).
- Chaque histoire garde sa place (piste et seconde, mémorisées toutes les 10 s, à la pause et en changeant d'histoire). Toucher une histoire commencée ouvre une fenêtre « Reprendre / Recommencer » avec la piste et le temps. Pas de fenêtre pour la musique, pour l'histoire déjà chargée, ni avant 15 s d'écoute de la première piste ; une histoire écoutée jusqu'au bout oublie sa place.
- Mode kiosque : lancement en tant que page d'accueil système, bouton retour désactivé.
- Lecture hors ligne à partir de fichiers audio locaux (mp3, m4a, m4b, wav, aac, ogg, flac ; extensions en majuscules acceptées). Un livre audio .m4b est lu comme une seule piste, sans ses chapitres.
- Réglages (glissement de gauche à droite sur le menu principal) : une seule page en liste, options oui/non en cases à cocher. En haut, sur une ligne : batterie, place occupée sur le stockage des histoires (carte SD si utilisée) et version.
  - Sans code : lecture et minuterie (durée, lancer la minuterie, finir la piste, éteindre à la fin), musique (aléatoire, répéter l'album), Wi-Fi marche / arrêt, Bluetooth et enceintes (recherche, appairage, connexion), mise à jour, Éteindre.
  - Options parent, cachées tant que le code à 4 chiffres n'est pas saisi (icône cadenas dans l'en-tête fixe des réglages, avec la batterie et le bouton fermer ; le code est créé au premier usage et reste valable jusqu'à la fermeture des réglages ; si le code est désactivé, tout est visible) :
  - son et écran : volume maximal (la barre de volume et les boutons du téléphone ne le dépassent pas, sur le haut-parleur, le casque jack ou une enceinte Bluetooth ; un casque jack branché est prioritaire : l'enceinte connectée est déconnectée, puis reconnectée au débranchement du casque ; pendant le réglage, le son passe à ce maximum pour l'entendre, puis revient 2 s après à sa position dans la barre du haut), luminosité (plafonnée à 60 %), délai de l'écran noir, normalisation du volume (Android 9+ : un compresseur ramène au même niveau les enregistrements trop forts ou trop doux, en direct, sans modifier les fichiers) ;
  - Wi-Fi : coupure automatique après 10 min, rechercher les réseaux et s'y connecter (mot de passe saisi dans Canto), transfert Wi-Fi ;
  - enceinte : « Associer (Android) » ;
  - dossiers Histoires et Musique détectés, accès aux fichiers et nouvelle recherche ;
  - code et kiosque : code parent (activable ou non), changement du code, pause du kiosque, retirer le kiosque ;
  - « Quitter vers Android ».

## Carte SD et stockage interne
Canto cherche les dossiers `Histoires` et `Musique` à la racine de chaque carte SD montée, puis dans le stockage interne, et affiche le contenu de tous les dossiers trouvés (carte SD en premier). Un sous-dossier de `Musique` est un album, comme un sous-dossier de `Histoires` est une histoire. L'insertion ou le retrait d'une carte relance la recherche automatiquement.

Sur Android 11 et plus, il faut accorder « Accès à tous les fichiers » (bouton dans les réglages) pour lire la carte SD, les fichiers `.nfo` et recevoir les transferts.

## Wi-Fi
Réglages → *Wi-Fi et transfert* : bouton pour activer ou couper le Wi-Fi (la boîte fonctionne sans, il ne sert qu'aux transferts et aux mises à jour), « Rechercher » liste les réseaux, « Connecter » s'y connecte ; pour un réseau protégé, le mot de passe se tape dans Canto. L'icône Wi-Fi de la barre du haut n'apparaît que lorsque le Wi-Fi est allumé (estompée hors connexion).
- Changer le Wi-Fi et ajouter un réseau demandent que Canto soit propriétaire de l'appareil (mode kiosque). Sinon Android refuse (« seul Canto propriétaire de l'appareil peut changer le Wi-Fi ») : voir Dépannage.
- « Couper le Wi-Fi après 10 min » (option parent, cochée par défaut) : le Wi-Fi s'éteint 10 min après avoir été allumé ou après la fin d'un transfert ; jamais pendant un transfert ou le téléchargement d'une mise à jour. Wi-Fi coupé, les mises à jour automatiques ne sont pas reçues.
- Pour lister les réseaux, Android exige l'autorisation « Position » et la localisation activée : en mode propriétaire, Canto se les accorde lui-même. Canto n'utilise pas la position.
- Réseaux WPA2 / WPA3 personnels et réseaux ouverts ; pas de réseaux d'entreprise (EAP) ni WEP.

**Transfert hors de la maison, depuis un autre smartphone** : activer le partage de connexion (point d'accès Wi-Fi) sur le smartphone, connecter la boîte à ce réseau depuis Canto, démarrer le transfert, puis ouvrir dans le navigateur du smartphone l'adresse affichée par la boîte. Aucun forfait de données n'est consommé par le transfert : tout passe directement entre les deux appareils.

## Interface web (bibliothèque et transfert)
1. Réglages → Wi-Fi et transfert → « Démarrer le transfert ». Le transfert s'arrête seul après 10 min sans aucune action sur la page (sinon la boîte ne se met pas en veille).
2. Sur un ordinateur ou un téléphone connecté au même Wi-Fi, ouvrir l'adresse affichée (ex. `http://192.168.1.20:8080`).
3. Pas de code à saisir : la page n'est accessible que sur le même Wi-Fi, pendant un transfert démarré depuis la boîte. Les onglets **Musique** et **Histoires** montrent les albums et les histoires de la boîte en tuiles (pochette, titre, pistes), avec le total (nombre, pistes, taille) et la place libre sur la boîte ; l'écoute n'est pas possible depuis le navigateur. Cinq tuiles par ligne, et à droite une fiche toujours affichée (« Sélectionner un album » tant que rien n'est choisi) : un clic sur une tuile y montre sa pochette et ses pistes, pour **télécharger** l'album (fichier .zip) ou **le supprimer** de la boîte. Un clic sur l'image de la fiche permet d'**ajouter ou changer la pochette** : « Charger une image… » (jpg ou png) ou un lien web que la boîte télécharge. La nouvelle pochette remplace les anciennes `cover.*` / `folder.*` du dossier.
4. Onglet **Ajouter à Musique** / **Ajouter à Histoires** : il ajoute à la rubrique ouverte (« Ajouter une histoire » ou « Ajouter un album » ; « Changer pour Musique / Histoires » pour l'autre rubrique). Glisser un dossier (ou plusieurs, ou tout le dossier `Histoires` ou `Musique`) ou utiliser « Choisir un dossier… » / « Choisir des fichiers… ».
5. La page vérifie chaque histoire avant l'envoi :
   - fichiers audio présents (sinon l'histoire est décochée) et ordre de lecture ;
   - image `cover`/`folder` (.jpg, .jpeg, .png) ; à défaut, une autre image du dossier est envoyée comme `cover` ; sans aucune image, « Charger une image… » (depuis l'ordinateur) ou un lien web vers une image, que la boîte télécharge elle-même après l'envoi (Wi-Fi avec accès à Internet) ;
   - fichiers ignorés (types non pris en charge), dossier déjà présent sur la boîte.
6. « Envoyer » : les fichiers déjà présents (même nom, même taille) ne sont pas renvoyés. Les sous-dossiers (CD1/, CD2/…) sont aplatis en `CD1_piste.mp3`.
   Pendant l'envoi, on peut continuer à ajouter des albums ou des histoires : ils restent dans la liste pour l'envoi suivant.
   Recharger ou fermer la page coupe l'envoi (le navigateur demande confirmation) : le fichier en cours est effacé sur la boîte, ceux déjà reçus restent, et il suffit de renvoyer le même dossier pour terminer (seuls les fichiers manquants partent).

Les fichiers sont écrits dans le premier dossier Histoires (ou Musique) réellement accessible en écriture (carte SD, sinon stockage interne ; sans dossier Musique, il est créé à côté du dossier Histoires) ; le dossier choisi est affiché en haut de l'onglet. Si aucun ne l'est, la page indique la cause, en général l'accès aux fichiers non accordé à Canto :

```
adb shell appops set --uid com.example.canto MANAGE_EXTERNAL_STORAGE allow                 # Android 11+
adb shell pm grant com.example.canto android.permission.WRITE_EXTERNAL_STORAGE          # Android 10 et moins
```

Ces autorisations sont perdues à chaque désinstallation.

## Mises à jour
GitHub compile l'APK à chaque push et le publie dans la release `apk-latest` avec un fichier `version.json`. Canto vérifie cette release au démarrage puis toutes les 6 h ; quand une version plus récente existe, « MAJ » s'affiche dans la barre d'état et le bouton **Installer** apparaît dans les réglages.

Pour qu'Android accepte la mise à jour, chaque APK doit être signé avec **la même clé**. À faire une seule fois :

1. Créer la clé (Java fournit `keytool`) et la garder précieusement, hors du dépôt :
   ```
   keytool -genkeypair -v -keystore canto.keystore -alias canto -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 canto.keystore > canto.keystore.b64      # macOS : base64 -i canto.keystore -o canto.keystore.b64
   ```
2. Sur GitHub : *Settings → Secrets and variables → Actions → New repository secret* :
   - `CANTO_KEYSTORE_B64` : contenu de `canto.keystore.b64`
   - `CANTO_KEYSTORE_PASSWORD` : mot de passe du keystore
   - `CANTO_KEY_ALIAS` : `canto`
   - `CANTO_KEY_PASSWORD` : mot de passe de la clé (si différent)
3. Relancer la compilation, désinstaller une dernière fois la version installée, installer le nouvel APK. Les suivantes s'installeront par-dessus.

Canto doit aussi être autorisé à installer des applications (proposé au premier essai, ou `adb shell appops set com.example.canto REQUEST_INSTALL_PACKAGES allow`). Android demande une confirmation à chaque installation, sauf à partir d'Android 12 une fois que Canto s'est mis à jour lui-même une première fois.

## Enceinte Bluetooth
**Voiture, téléphone ou appareil qui affiche un code** : en mode kiosque, Android ne peut pas afficher la fenêtre du code d'association sur la boîte, et l'association échoue (« impossible d'associer »). Procédure :
1. Réglages → *Enceinte* → **Associer (Android)** : Canto sort du mode kiosque et ouvre l'écran Bluetooth d'Android.
2. Rester sur cet écran (c'est lui qui rend la boîte visible et affiche la fenêtre du code).
3. Lancer l'association **depuis l'autre appareil** (la voiture en premier), vérifier que le code est identique et valider sur la boîte.
4. Bouton Accueil : retour à Canto. L'association n'est à faire qu'une fois.

« Associer (Android) » met aussi le **kiosque en pause pendant 5 minutes** : la barre d'Android et les notifications restent accessibles, même de retour dans Canto. Si la demande d'association arrive en notification (« Demande d'association »), glisser depuis le haut de l'écran pour l'ouvrir. Le bouton « Pause du kiosque (5 min) » (réglages → enceinte, ou code et kiosque) fait la même chose sans ouvrir Android ; « Reprendre » rétablit le kiosque tout de suite, sinon il revient seul au bout de 5 minutes.

Réglages → *Enceinte* : bouton « Bluetooth : activé / désactivé » (le couper économise la batterie quand aucune enceinte ne sert ; Canto ne le rallume jamais seul, sauf au réveil de la veille s'il était allumé avant). Pour une enceinte : activer le Bluetooth, mettre l'enceinte en mode appairage, **Rechercher**, puis **Appairer**. Une enceinte déjà appairée se connecte avec **Connecter**. Avant Android 12, Android exige l'autorisation « Position » pour rechercher des appareils Bluetooth : elle n'est demandée qu'au moment d'appuyer sur **Rechercher**, et Canto n'utilise pas la position. Les enceintes déjà appairées se connectent sans elle. Si la connexion échoue depuis Canto, **Réglages Android** ouvre l'écran Bluetooth du système.
- « Couper le Bluetooth après 10 min sans enceinte ni lecture » (cochée par défaut) : le Bluetooth s'éteint s'il reste 10 min sans aucun appareil connecté, ou 10 min sans rien lire ; jamais pendant la pause du kiosque (association en cours).

## Mode kiosque (propriétaire de l'appareil)
Sans réglage particulier, Canto s'épingle à l'écran (Android peut alors afficher « L'application est épinglée »). Pour un vrai mode kiosque, rendre Canto **propriétaire de l'appareil**, une seule fois, par ADB (câble ou Wi-Fi) :

```
adb shell dpm set-device-owner com.example.canto/.CantoAdminReceiver
```

Conditions : aucun compte (Google ou autre) configuré sur le téléphone. Ensuite :
- épinglage sans aucun message, Canto reste l'écran d'accueil ;
- l'écran de verrouillage d'Android est désactivé (sauf si un code Android est défini) : le bouton marche/arrêt éteint et rallume l'écran directement sur Canto ;
- le menu du bouton marche/arrêt (éteindre, redémarrer) reste disponible ;
- les mises à jour s'installent sans confirmation.

Le statut reste après un redémarrage et après les mises à jour. Pour accéder au téléphone, réglages → **Quitter vers Android** (le bouton accueil ramène à Canto). Pour désinstaller Canto, d'abord réglages → **Retirer kiosque** (confirmation) : Canto redevient une app ordinaire.

> Une app propriétaire ne peut pas être désinstallée sans retirer ce statut depuis l'app. Si Canto ne démarrait plus du tout, seule une réinitialisation du téléphone (mode recovery) permettrait de s'en défaire.

## Extinction
Le bouton « Éteindre » des réglages éteint le téléphone via `su` si l'appareil est rooté. Sinon, il ouvre le menu d'extinction du système grâce au service d'accessibilité Canto : à activer une fois dans *Réglages Android → Accessibilité → Canto*.

> À faire avant de fermer la boîte qui cache les boutons du téléphone : accorder l'accès aux fichiers et activer le service d'accessibilité, car ces écrans système nécessitent le bouton retour.

## Écran, lecture et veille
- **Bouton marche/arrêt du téléphone** : éteint ou rallume l'écran, rien d'autre ; la lecture continue écran éteint.
- **Écran noir automatique** pendant la lecture (délai réglable) : seul l'écran devient noir, un toucher le rallume.
- **Veille automatique**, adaptée à l'enfant : sans lecture ni toucher, l'écran passe au noir au délai choisi (« Écran noir après », 2 min par défaut), puis 1 minute plus tard Canto éteint l'écran (1 minute après un appui sur le bouton marche/arrêt), suspend la vérification des mises à jour et coupe le Wi-Fi et le Bluetooth. Un appui sur le bouton marche/arrêt rallume Canto instantanément (pas de redémarrage) ; le Wi-Fi et le Bluetooth reviennent s'ils étaient allumés.
- **Minuterie de veille** (Réglages > Lecture et minuterie) : durée de 5 à 90 min, lancée à la main pour une seule fois ; toucher l'écran ne la relance pas. Un sablier et les minutes restantes s'affichent dans la barre du haut. À la fin, le son baisse en 10 s puis la lecture se met en pause et l'écran passe au noir. Options : « Finir la piste » (la piste en cours va jusqu'au bout avant l'arrêt) et « Éteindre le téléphone » (extinction réelle avec root ; sans root, cas du Lenovo K6, veille profonde immédiate : écran éteint, Wi-Fi et Bluetooth coupés).
- **Exceptions** : pas de veille pendant un transfert Wi-Fi (page web ouverte) ; le Bluetooth reste allumé si une enceinte est connectée.
- Éteindre l'écran demande que Canto soit propriétaire de l'appareil ; après la mise à jour qui ajoute ce droit, redémarrer le téléphone une fois. Sans lui, l'écran devient noir et Android l'éteint à son propre délai. Couper le Wi-Fi demande aussi le statut de propriétaire ; couper le Bluetooth, l'autorisation « Appareils à proximité » (Android 12+).
- Sans root, Canto ne peut pas éteindre le téléphone : Android s'éteint lui-même quand la batterie est vide. Avec root, une extinction de sécurité vers 10 % serait possible (non fait pour l'instant).

## Root (facultatif)
Vérifier si le téléphone est rooté (téléphone connecté en ADB, voir Dépannage) :
```
adb devices              # le téléphone doit apparaître comme « device »
adb shell su -c id
```
- `uid=0(root) ...` : rooté.
- `su: inaccessible or not found` : pas rooté (cas actuel du Lenovo K6).
- `adb: no devices/emulators found` : ADB n'est pas connecté, le test n'a pas eu lieu.

Rooter un téléphone sous LineageOS (bootloader déjà déverrouillé pour installer LineageOS) se fait avec Magisk : récupérer le `boot.img` de la version de LineageOS installée, le patcher avec l'app Magisk, puis `fastboot flash boot magisk_patched.img` (garder le `boot.img` d'origine pour revenir en arrière). Les données et Canto (propriétaire de l'appareil compris) sont conservés. Magisk demande d'autoriser chaque app à utiliser `su` : l'autoriser pour Canto avant de refermer la boîte, la fenêtre pouvant être masquée en mode kiosque.

## Organisation des dossiers
L'application scanne un répertoire racine défini (par exemple /sdcard/Histoires/ ou /storage/emulated/0/Histoires/). Chaque sous-dossier représente une tuile.

Structure requise :
```text
/sdcard/Histoires/
  ├── 01_Boucle_d_or/
  │   ├── cover.jpg
  │   ├── piste_01.mp3
  │   └── piste_02.mp3
/sdcard/Musique/
  ├── Comptines/
  │   ├── cover.jpg
  │   ├── chanson1.m4a
  │   └── chanson2.m4a
```

## Vérification avant envoi sur GitHub
Le script `scripts/check-secrets.sh` refuse les clés de signature, fichiers de configuration locale (`local.properties`…), APK, fichiers audio, fichiers de plus de 5 Mo et tout contenu ressemblant à un mot de passe ou un jeton. Il tourne :

- avant chaque `git push`, via le hook `.githooks/pre-push`, à activer une fois par clone :
  ```
  git config core.hooksPath .githooks
  ```
- au début de chaque compilation GitHub, en filet de sécurité.

Un faux positif se marque en ajoutant `secret-scan: ignore` sur la ligne concernée.

## Dépannage
- **Canto se ferme dès son lancement** (par exemple après une mise à jour en mode kiosque) : redémarrer le téléphone. Si le problème persiste, récupérer le rapport de plantage par ADB et le transmettre :
  ```
  adb logcat -d -b crash
  ```
- **Canto n'est plus propriétaire de l'appareil** (Réglages > Code et kiosque affiche « Simple », le Wi-Fi ne se change plus) : téléphone branché en ADB, sans compte configuré :
  ```
  adb shell dpm set-device-owner com.example.canto/.CantoAdminReceiver
  adb shell dumpsys device_policy | grep -A3 "Device Owner"
  ```
- **Installer une version à la main** (même en mode propriétaire, la signature étant identique) :
  ```
  adb install -r canto.apk
  ```
- **Relancer Canto sans redémarrer le téléphone** :
  ```
  adb shell am force-stop com.example.canto
  adb shell am start -n com.example.canto/.MainActivity
  ```
- **ADB sans câble** (Android 11+, ordinateur et téléphone sur le même Wi-Fi) :
  1. Sur le téléphone : options pour les développeurs → « Débogage sans fil » → l'activer → « Associer l'appareil avec un code ».
  2. Sur l'ordinateur, avec l'adresse et le port affichés dans la fenêtre d'association, puis saisir le code affiché :
     ```
     adb pair 192.168.1.9:PORT_DASSOCIATION
     ```
  3. Puis se connecter avec le port affiché sur l'écran « Débogage sans fil » (différent du port d'association) :
     ```
     adb connect 192.168.1.9:PORT_AFFICHE
     ```
  L'association n'est à faire qu'une fois ; ensuite seul `adb connect` est nécessaire (le port change à chaque activation du débogage sans fil). Sur les versions plus anciennes : « Débogage ADB par le réseau », puis `adb connect IP:5555`.

## Prochaines étapes
Voir [TODO.md](TODO.md).
