# Connexion et vérification iSport

Le site garde le compte iSport comme référence. Un déploiement vierge ne propose que le mot de passe. Les tables ajoutées par community.sql sont indépendantes des comptes et des rencontres existantes.

## Fournisseurs

1. Dans Google Auth Platform, créer un client Web pour l’origine HTTPS exacte du site. Renseigner les adresses publiques d’accueil et de confidentialité. Les boutons utilisent Google Identity Services sans clé secrète. Pour le chargement interorigine, configurer Referrer-Policy sur strict-origin-when-cross-origin.
2. Renseigner uniquement le client public dans le champ google_client de la ligne slot = 1 de la table identity_config. Les identifiants reçus sont contrôlés côté Spring avec les clés publiques Google, l’émetteur, le destinataire, la date d’expiration, l’adresse et un défi à usage unique. Une adresse déjà connue doit être associée depuis une session du compte existant. Une adresse externe à Gmail sans domaine Workspace doit d’abord être confirmée par code.
3. Pour le courrier, utiliser un compte d’envoi dédié de préférence. Le script Code.gs s’exécute avec les droits d’envoi de son propriétaire et contacte uniquement l’API publique définie dans le fichier. Il ne lit aucun message. Son déploiement comme application web accessible sur Internet doit être approuvé explicitement par son propriétaire. L’accès public peut consommer son quota même en cas d’appels non aboutis. Garder mail_url à NULL tant que ce déploiement n’est pas autorisé et validé. Ne jamais déposer l’URL de déploiement dans le dépôt ou le navigateur des utilisateurs.
4. Une fois autorisé, configurer mail_url côté serveur sur l’URL HTTPS de déploiement Apps Script terminée par /exec. Aucun mot de passe Gmail ni accès à une boîte de réception ne sont nécessaires. Pour retirer un bouton, mettre le champ correspondant à NULL. Avant de désactiver Google, prévoir un autre accès pour les comptes ayant google_only à vrai.

## Vérifications

- GET /api/auth/options expose le client public et un booléen pour le courrier. Aucun secret de service.
- Un compte ayant un mot de passe se connecte comme avant. Profil, Compte et sécurité permet de confirmer l’adresse et de lier Google. Pour utiliser Flutter avec un nouveau compte Google, créer un premier mot de passe depuis le site avec une nouvelle confirmation Google.
- Un code est valable dix minutes. Cinq tentatives par code, une demande par minute et six par jour par compte et adresse, avec un plafond global de 80 demandes par jour UTC. Le changement d’adresse invalide la preuve. La confirmation reste facultative pour les anciens comptes. Elle est obligatoire avant la création d’un compte par mot de passe si le relais est configuré. Il ne s’agit pas de double authentification.
- L’envoi externe se fait après validation de la transaction. Seul un ticket aléatoire valable 25 secondes permet au relais de retirer une enveloppe une fois. Aucun destinataire ni texte fourni par un appelant du script n’est accepté. Les demandes d’inscription sont temporaires dans PostgreSQL avec un mot de passe haché et une empreinte du code. La validation refuse les demandes expirées et les nouvelles demandes purgent les anciennes. Les tickets de livraison restent en mémoire sur une seule instance. Pour plusieurs réplicas, les déplacer vers un stockage partagé avec retrait atomique et expiration.
- Exécuter les tests du module backend, dont IdentityTest et SignupTest, avec une base de test isolée. Vérifier aussi les parcours réels de connexion et d’envoi avec un compte contrôlé avant d’annoncer la disponibilité du service.

Documentation Google sur la [validation des jetons](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token), [MailApp](https://developers.google.com/apps-script/reference/mail/mail-app) et les [quotas](https://developers.google.com/apps-script/guides/services/quotas).
