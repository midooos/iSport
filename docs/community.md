# iSport après la soutenance

Cette évolution reprend le client React, le serveur Spring Boot, les jetons existants et la base PostgreSQL du projet. Le client Flutter utilise toujours le contrat standard des rencontres et des notifications.

## Accès et données

Au premier démarrage, le serveur exécute `community.sql` après l'initialisation de JPA. Les tables ajoutées commencent par `community_`. Les profils sportifs restent invisibles jusqu'au consentement du membre. Aucune fiche publique ne contient l'e-mail, le statut des paiements d'un tiers ou la liste individuelle des présences.

Pour initialiser une installation vierge, l'exploitant crée un secret aléatoire de 32 octets en base64url et place **uniquement** son empreinte SHA-256 hexadécimale dans `community_activation(slot,digest)` au numéro 1 par une requête paramétrée, hors du dépôt. Le titulaire se connecte avec son compte habituel et saisit ce code sur `/admin`. La transaction verrouille puis consomme l'empreinte. La clé primaire de `community_admin` limite l'installation à un seul administrateur. Ne jamais mettre de code d'activation dans une URL, un fichier public, une capture ou une variable Vite.

Les accès à la modération et aux offres sont vérifiés sur le serveur. Un signalement conserve un extrait pour examen. Une suspension invalide les prochains accès privés. Un retrait masque le message et le retire des compteurs, ou annule la rencontre.

## Parcours à vérifier

1. Dans Profil, activer la visibilité du profil sportif et renseigner ville, sport et disponibilités. Un second compte peut rechercher le joueur et l'inviter.
2. Ouvrir le chat de la même rencontre dans deux sessions. Le serveur répond à `GET /api/live?since=...` avec un curseur opaque après validation d'une transaction ou après 20 secondes. Le client recharge les ressources autorisées via leur API habituelle. Si le canal est indisponible, le chat web vérifie les messages toutes les 4,5 secondes. Flutter vérifie toutes les 4 secondes lorsque la discussion est au premier plan.
3. Compléter une rencontre, inscrire un autre compte en liste d'attente, libérer une place. L'inscription suivante se fait sous le verrou de la rencontre. Après le début, seul l'organisateur renseigne la présence.
4. Dans Terrains, soumettre un terrain, le valider avec le compte administrateur puis publier un créneau. Deux réservations concurrentes ne peuvent pas obtenir la même place. Le club déclare le règlement sur place.
5. Dans les offres, demander un essai puis examiner la demande dans Administration. Les montants Pro, visibilité, annonces et publicité sont des simulations. Aucun paiement en ligne ou renouvellement automatique.

## Exploitation

Le canal d'actualisation cible une seule instance Spring. En cas de passage à plusieurs instances, distribuer les invalidations entre elles. Les alertes sont internes à l'application. Les rôles, relations, réservations, signalements et messages sont persistés en base. Pour un retour à la version précédente, redéployer le client et le serveur précédents sans supprimer les tables supplémentaires.

Vérifications locales dans les dossiers respectifs

- backend — `mvn test`, dont `CommunityIntegrationTest`
- frontend — `npm run lint`, `node --test test/*.test.js` et `npm run build`
- mobile — `flutter analyze` et `flutter test` avec un SDK Dart 3.14 compatible.
