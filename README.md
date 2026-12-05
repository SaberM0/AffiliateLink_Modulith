# AffiliateLink - Plateforme d'Affiliation Sécurisée (Spring Security + JWT + Spring Modulith)

Plateforme d'affiliation modulaire conçue avec **Spring Boot 3.4.5**, **Spring Modulith 1.3.5**, **Spring Security 6** et **JJWT 0.12.6**.

Ce projet répond aux exigences fonctionnelles, architecturales et de sécurité du cahier des charges (**Authentification JWT courte durée**, **Refresh Token avec rotation et révocation**, **Autorisation par rôles**, **Protection IDOR par propriété des données**, **Loi 09-08**, **Spring Modulith**).

---

## 📑 Sommaire & Livrables de Conception

- **User Stories & Critères d'acceptation :** [docs/USER_STORIES.md](docs/USER_STORIES.md)
- **Diagramme de classes (intégration sécurité) :** [docs/CLASS_DIAGRAM.md](docs/CLASS_DIAGRAM.md)

---

## 🛡️ Architecture & Chaîne de Filtres Spring Security

### Schéma de la chaîne de filtres (`SecurityFilterChain`)

```mermaid
flowchart TD
    Req["Requête HTTP entrante"] --> SC["1. SecurityContextHolderFilter"]
    SC --> JWT["2. JwtAuthenticationFilter (OncePerRequestFilter)"]
    JWT -->|"Header Bearer absent, expiré ou invalide"| Clear["Contexte vide (Anonymous)"]
    JWT -->|"JWT valide + compte ACTIVE"| AuthCtx["SecurityContext peuplé (CurrentUser + ROLE_*)"]
    Clear --> ET["3. ExceptionTranslationFilter"]
    AuthCtx --> ET
    ET --> AF["4. AuthorizationFilter (règles HTTP)"]
    AF -->|"Route publique (/api/auth/**)"| Ctrl
    AF -->|"Anonyme sur route protégée"| EP["ProblemDetailAuthenticationEntryPoint -> HTTP 401"]
    AF -->|"Rôle insuffisant"| ADH["ProblemDetailAccessDeniedHandler -> HTTP 403"]
    AF -->|"Rôle HTTP OK"| Ctrl["5. DispatcherServlet / Contrôleur + @PreAuthorize"]
    Ctrl -->|"Contrôle méthode/propriété refusé (AccessDeniedException)"| Advice["GlobalExceptionHandler -> HTTP 403 ProblemDetail"]
    Ctrl -->|"Authentification refusée (BadCredentials / Disabled)"| Advice401["GlobalExceptionHandler -> HTTP 401 ProblemDetail"]
    Ctrl -->|"Autorisé"| Res["6. Service métier -> Réponse HTTP 200 / 201 / 204"]
```

### Trajet d'une requête autorisée vs refusée

1. **Requête autorisée (ex. `POST /api/offres` par un Advertiser actif) :**
   - `JwtAuthenticationFilter` extrait le token depuis `Authorization: Bearer <accessToken>`, vérifie la signature HMAC-SHA256 et l'expiration via `JwtService`, charge le `CurrentUser` via `ProfileUserDetailsService`, vérifie que `isEnabled() == true` (`ACTIVE`), puis place un `UsernamePasswordAuthenticationToken` dans le `SecurityContextHolder`.
   - `AuthorizationFilter` valide que l'utilisateur possède `ROLE_ADVERTISER`.
   - Le contrôleur exécute `@PreAuthorize("hasRole('ADVERTISER')")` et injecte `@AuthenticationPrincipal CurrentUser`.
   - Le service vérifie la **propriété** (`request.advertiserId().equals(currentUser.profileId())`), exécute le traitement transactionnel et retourne `201 Created`.

2. **Requête refusée — Distinction `401 Unauthorized` vs `403 Forbidden` :**
   - **`401 Unauthorized` (Qui êtes-vous ?) :**
     - Aucun header `Authorization: Bearer ...` sur une route protégée, token malformé, signature invalide, token expiré ou compte suspendu (`isEnabled() == false`) → intercepté par `ProblemDetailAuthenticationEntryPoint`.
     - Échec sur `POST /api/auth/login` (mauvais mot de passe, compte `PENDING` ou `SUSPENDED`) ou sur `POST /api/auth/refresh` (token inconnu, expiré ou révoqué) → intercepté par `GlobalExceptionHandler`.
   - **`403 Forbidden` (Vous êtes identifié, mais vous n'avez pas le droit) :**
     - Un utilisateur authentifié tente une route d'un autre rôle (ex. `PUBLISHER` sur `POST /api/offres` ou `PATCH /api/admin/profiles/{id}/status`) → intercepté par `ProblemDetailAccessDeniedHandler` ou `GlobalExceptionHandler` (`AccessDeniedException`).
     - Un `ADVERTISER` authentifié tente une action sur l'identifiant, l'offre ou la campagne d'une **autre marque** (protection **IDOR**) → lève `AccessDeniedException` dans `OffreServiceImpl` / `CampaignServiceImpl`, converti en `403 ProblemDetail` par `GlobalExceptionHandler`.

> **Format uniforme des erreurs :** Toutes les erreurs de sécurité (`401`, `403`) suivent le standard **RFC 7807 (`ProblemDetail`)** (`status`, `title`, `detail`, `instance`), identique aux erreurs métier (`400`, `404`, `409`).

---

## 🔐 Choix de Sécurité & Documentation Consultée

| Choix technique | Justification | Documentation officielle consultée |
|---|---|---|
| **Session Stateless (`STATELESS`) + CSRF désactivé** | API REST pure authentifiée par header `Bearer` (pas de cookies de session). | [Spring Security — Architecture & Servlet Filters](https://docs.spring.io/spring-security/reference/servlet/architecture.html) |
| **Filtre `OncePerRequestFilter` (`JwtAuthenticationFilter`)** | Garantit une seule exécution par requête avant `UsernamePasswordAuthenticationFilter`. | [Spring Security — OncePerRequestFilter](https://docs.spring.io/spring-security/reference/servlet/authentication/architecture.html) |
| **Access Token JWT courte durée (15 min) signé HMAC-SHA256** | Limite la fenêtre d'exposition en cas de fuite ; secret injecté uniquement par variable d'environnement (`JWT_SECRET`). | [RFC 7519 — JSON Web Token](https://datatracker.ietf.org/doc/html/rfc7519) & [JJWT 0.12.x](https://github.com/jwtk/jjwt) |
| **Refresh Token opaque en base avec rotation & révocation** | Permet la prolongation transparente de session, la déconnexion (`logout`) et la révocation immédiate à la suspension (`ProfileSuspended`). | [OAuth 2.0 Refresh Token Rotation](https://datatracker.ietf.org/doc/html/rfc6749#section-1.5) |
| **Hachage BCrypt (`BCryptPasswordEncoder`)** | Hachage adaptatif salé : aucun mot de passe stocké ou renvoyé en clair. | [Spring Security — Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) |
| **Défense en profondeur (`SecurityFilterChain` + `@PreAuthorize` + Service Ownership)** | Contrôle de rôle au niveau HTTP et méthode (`@EnableMethodSecurity`), contrôle de propriété métier contre les attaques IDOR. | [Spring Security — Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html) |
| **Erreurs RFC 7807 `ProblemDetail`** | Format d'erreur unifié entre la chaîne de filtres (`AuthenticationEntryPoint` / `AccessDeniedHandler`) et `@RestControllerAdvice`. | [RFC 7807 — Problem Details for HTTP APIs](https://datatracker.ietf.org/doc/html/rfc7807) |
| **Découplage Spring Modulith** | `common` (`OPEN`) partage `Role` et `CurrentUser` ; `security` consomme `profile` uniquement via `ProfileApi` et écoute `ProfileSuspended`. | [Spring Modulith Reference](https://docs.spring.io/spring-modulith/reference/) |
| **Conformité Loi 09-08** | Aucun email, nom, mot de passe ou token n'est journalisé dans les logs applicatifs. | [Loi marocaine n° 09-08 (CNDP)](https://www.cndp.ma/fr/reglementation/loi-09-08.html) |

---

## 📡 Matrice des Endpoints & Autorisations

### Authentification (`/api/auth` — Public)

| Méthode | URL | Accès | Description |
|---|---|---|---|
| `POST` | `/api/auth/register/publisher` | Public | Inscription Publisher (`PENDING`, mot de passe haché BCrypt) |
| `POST` | `/api/auth/register/advertiser` | Public | Inscription Advertiser (`PENDING`, mot de passe haché BCrypt) |
| `POST` | `/api/auth/login` | Public | Connexion (`ACTIVE` requis) → `accessToken` + `refreshToken` |
| `POST` | `/api/auth/refresh` | Public | Renouvellement + rotation du `refreshToken` |
| `POST` | `/api/auth/logout` | Public | Déconnexion : révocation du `refreshToken` (`204`) |

### Profils (`/api/admin`, `/api/publishers`, `/api/advertisers`)

| Méthode | URL | Rôles autorisés | Règle complémentaire |
|---|---|---|---|
| `PATCH` | `/api/admin/profiles/{id}/status` | `ADMIN` | Publie `ProfileSuspended` à la suspension (révoque les tokens et met en pause les campagnes) |
| `GET` | `/api/publishers` | `ADMIN` | Liste de tous les publishers |
| `GET` | `/api/publishers/{id}` | `ADMIN`, `PUBLISHER` | Un publisher ne peut consulter que son propre profil |
| `GET` | `/api/advertisers` | `ADMIN` | Liste de tous les advertisers |
| `GET` | `/api/advertisers/{id}` | `ADMIN`, `ADVERTISER` | Un advertiser ne peut consulter que son propre profil |

### Offres & Campagnes (`/api/offres`, `/api/campaigns`)

| Méthode | URL | Rôles autorisés | Règle de propriété (IDOR) |
|---|---|---|---|
| `POST` | `/api/offres` | `ADVERTISER` | `advertiserId` doit correspondre au profil authentifié |
| `PUT` | `/api/offres/{id}` | `ADVERTISER` | L'offre doit appartenir à l'advertiser authentifié |
| `GET` | `/api/offres` | Authentifié | Tous les rôles actifs (`ADMIN`, `ADVERTISER`, `PUBLISHER`) |
| `GET` | `/api/offres/{id}` | Authentifié | Tous les rôles actifs |
| `POST` | `/api/offres/{id}/campaigns` | `ADVERTISER` | L'offre parente doit appartenir à l'advertiser authentifié |
| `PATCH` | `/api/campaigns/{id}/status` | `ADVERTISER` | La campagne doit appartenir à une offre de l'advertiser authentifié |
| `GET` | `/api/campaigns?status=ACTIVE` | Authentifié | Tous les rôles actifs |

---

## 🚀 Démarrage & Utilisation de l'API

### 1. Variables d'environnement requises (aucun secret en dur dans le dépôt)

Copiez `.env.example` en `.env` (ignoré par Git) ou exportez les variables avant de lancer l'application :

```powershell
# Clé HMAC-SHA256 encodée en Base64 (minimum 256 bits / 32 octets)
$env:JWT_SECRET = "<VOTRE_CLE_BASE64_256_BITS>"

# Compte administrateur initialisé automatiquement au démarrage (optionnel)
$env:APP_ADMIN_EMAIL = "admin@affiliatelink.ma"
$env:APP_ADMIN_PASSWORD = "<VOTRE_MOT_DE_PASSE_ADMIN>"
```

### 2. Démarrer PostgreSQL & l'application

```bash
docker compose up -d
mvn spring-boot:run
```
L'API démarre sur **`http://localhost:8080`** et exécute automatiquement les migrations Flyway (`V1`, `V2`, `V3`).

### 3. Tester l'API

Une collection Postman complète prête à l'emploi est disponible dans [affiliate_postman_collection.json](affiliate_postman_collection.json).

### 4. Exécuter les tests

```bash
# Tests unitaires (*Test) + architecture Spring Modulith (sans Docker)
mvn clean test

# Suite complète (*Test + *ControllerIT + *RepositoryIT + *ModuleIT + it/*IT avec Testcontainers + JaCoCo >= 60%)
mvn clean verify
```
