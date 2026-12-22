# BrowserLC

Navigateur Android simple et gratuit (Kotlin, WebView). Android 8 et plus.

## Obtenir l'APK
1. Onglet **Actions** > **Build APK debug** > **Run workflow**.
2. Cocher **Publier l'APK dans une GitHub Release** pour un lien de téléchargement direct (onglet **Releases**), sinon l'APK est dans les artefacts du run.
3. Installer l'APK (autoriser les sources inconnues si Android le demande).

## Signature
Les secrets GitHub `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD` et `KEY_ALIAS` permettent de signer chaque APK avec la même clé, pour que les mises à jour s'installent par-dessus. Ne jamais mettre la clé dans le dépôt.
