# User Stories & Critères d'Acceptation — Sécurité Spring Security

Ce document regroupe les user stories issues du besoin client (*CTO Samlali Amine*) pour sécuriser la plateforme **AffiliateLink** avant l'ouverture de la bêta.

---

## US-01 : Inscription sécurisée (Publisher & Advertiser)

**En tant que** visiteur (Publisher ou Advertiser),  
**Je veux** créer mon compte avec un mot de passe sécurisé,  
**Afin de** pouvoir m'authentifier ultérieurement sur la plateforme après validation par un administrateur.

### Critères d'acceptation
- **CA1 :** L'endpoint `POST /api/auth/register/publisher` et `POST /api/auth/register/advertiser` sont accessibles sans authentification.
- **CA2 :** Le mot de passe est obligatoire (minimum 8 caractères) et **haché avec BCrypt** avant persistance en base.
- **CA3 :** Le mot de passe n'est **jamais renvoyé** dans la réponse JSON ni écrit dans les logs.
- **CA4 :** Le profil est créé avec le statut initial `PENDING` et le rôle correspondant (`PUBLISHER` ou `ADVERTISER`).
- **CA5 :** Si l'email existe déjà sur la plateforme, la requête échoue avec le code HTTP `409 Conflict` au format `ProblemDetail`.
- **CA6 :** Si les données sont invalides (email mal formé, mot de passe trop court, champs manquants), la requête échoue avec `400 Bad Request` (`ProblemDetail`).

---

## US-02 : Authentification par JWT (Connexion)

**En tant qu'** utilisateur enregistré (Publisher, Advertiser ou Admin),  
**Je veux** me connecter avec mon email et mon mot de passe afin d'obtenir un Access Token JWT et un Refresh Token,  
**Afin d'** accéder aux endpoints correspondant à mon rôle.

### Critères d'acceptation
- **CA1 :** `POST /api/auth/login` est accessible publiquement.
- **CA2 :** Si les identifiants sont valides et que le compte est au statut `ACTIVE`, l'API retourne `200 OK` avec un `accessToken` JWT de courte durée (15 minutes), un `refreshToken` (7 jours), le type `Bearer`, la durée d'expiration, le `profileId` et le `role`.
- **CA3 :** Si le mot de passe est incorrect ou l'utilisateur inconnu, l'API retourne `401 Unauthorized` (`ProblemDetail`).
- **CA4 :** Si le compte n'est pas `ACTIVE` (`PENDING` ou `SUSPENDED`), **aucun token n'est délivré** et l'API retourne `401 Unauthorized` (`ProblemDetail`).
- **CA5 :** Aucune donnée personnelle (email, mot de passe, token) n'est écrite dans les logs applicatifs (conformité Loi 09-08).

---

## US-03 : Renouvellement automatique de session (Refresh Token)

**En tant qu'** utilisateur connecté dont l'Access Token a expiré,  
**Je veux** renouveler mon Access Token à l'aide de mon Refresh Token sans retaper mon mot de passe,  
**Afin de** prolonger automatiquement ma session tant que j'utilise la plateforme.

### Critères d'acceptation
- **CA1 :** `POST /api/auth/refresh` accepte un `refreshToken` valide, non expiré et non révoqué.
- **CA2 :** Le serveur génère un **nouvel `accessToken`** et effectue une **rotation du `refreshToken`** (l'ancien est révoqué et remplacé par un nouveau).
- **CA3 :** Si le `refreshToken` est inconnu, expiré ou déjà révoqué, l'API retourne `401 Unauthorized` (`ProblemDetail`).
- **CA4 :** Si le compte associé entre-temps n'est plus `ACTIVE` (`SUSPENDED`), le renouvellement est refusé (`401 Unauthorized`) et le refresh token est révoqué.

---

## US-04 : Déconnexion (Logout)

**En tant qu'** utilisateur authentifié,  
**Je veux** me déconnecter de la plateforme,  
**Afin d'** invalider immédiatement mon Refresh Token pour empêcher tout renouvellement ultérieur.

### Critères d'acceptation
- **CA1 :** `POST /api/auth/logout` accepte le `refreshToken` à invalider.
- **CA2 :** Le `refreshToken` est marqué `revoked = true` en base de données et l'API retourne `204 No Content`.
- **CA3 :** Toute tentative ultérieure d'utiliser ce `refreshToken` sur `POST /api/auth/refresh` échoue avec `401 Unauthorized`.
- **CA4 :** Un `refreshToken` inconnu ou invalide sur `/api/auth/logout` retourne `401 Unauthorized` (`ProblemDetail`).

---

## US-05 : Autorisation par rôle (`ADMIN`, `ADVERTISER`, `PUBLISHER`)

**En tant que** CTO d'AffiliateLink,  
**Je veux** restreindre l'accès à chaque endpoint selon le rôle de l'utilisateur authentifié,  
**Afin qu'** un utilisateur ne puisse jamais exécuter d'opérations réservées à un autre rôle.

### Critères d'acceptation
- **CA1 :** Toute requête vers une route protégée sans token JWT valide échoue avec `401 Unauthorized` (`ProblemDetail`).
- **CA2 :** Seul le rôle `ADMIN` peut accéder à `PATCH /api/admin/profiles/{id}/status`, `GET /api/publishers` et `GET /api/advertisers`. Un `ADVERTISER` ou `PUBLISHER` reçoit `403 Forbidden` (`ProblemDetail`).
- **CA3 :** Seul le rôle `ADVERTISER` peut créer/modifier des offres (`POST /api/offres`, `PUT /api/offres/{id}`), créer des campagnes (`POST /api/offres/{id}/campaigns`) et changer le statut d'une campagne (`PATCH /api/campaigns/{id}/status`). Un `PUBLISHER` ou `ADMIN` reçoit `403 Forbidden`.
- **CA4 :** Les utilisateurs authentifiés (`ADMIN`, `ADVERTISER`, `PUBLISHER`) peuvent consulter les offres (`GET /api/offres`, `GET /api/offres/{id}`) et les campagnes actives (`GET /api/campaigns`).
- **CA5 :** Un `PUBLISHER` ne peut consulter que son propre détail (`GET /api/publishers/{id}`) sauf s'il est `ADMIN`. Un `ADVERTISER` ne peut consulter que son propre détail (`GET /api/advertisers/{id}`) sauf s'il est `ADMIN`.

---

## US-06 : Contrôle de propriété des données (Protection IDOR)

**En tant qu'** Advertiser authentifié,  
**Je veux** pouvoir gérer uniquement mes propres offres et mes propres campagnes,  
**Afin qu'** aucune autre marque ne puisse créer, modifier ou piloter des campagnes en mon nom en modifiant un identifiant dans la requête.

### Critères d'acceptation
- **CA1 :** Lors de `POST /api/offres`, si `advertiserId` fourni diffère de l'identifiant du profil authentifié, la requête est refusée avec `403 Forbidden` (`ProblemDetail`).
- **CA2 :** Lors de `PUT /api/offres/{id}` ou `POST /api/offres/{id}/campaigns`, si l'offre appartient à un autre `advertiserId`, la requête est refusée avec `403 Forbidden` (`ProblemDetail`).
- **CA3 :** Lors de `PATCH /api/campaigns/{id}/status`, si la campagne appartient à une offre d'un autre `advertiserId`, la requête est refusée avec `403 Forbidden` (`ProblemDetail`).
- **CA4 :** Si la ressource n'existe pas (`id` inexistant), l'API continue de renvoyer `404 Not Found` (`ProblemDetail`).
