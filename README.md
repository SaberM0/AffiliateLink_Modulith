# AffiliateLink - Plateforme d'Affiliation (Sprint 3 - Brief 3)

Plateforme d'affiliation modulaire conçue avec **Spring Boot 3.3.4**, **Spring Modulith 1.2.4** et **MapStruct 1.5.5.Final**. Ce projet implémente l'architecture modulaire stricte regroupant le module **Profile** (identité, annonceurs et affiliés) et le module **Offer** (offres d'affiliation, campagnes marketing et gestion des tags), coordonnés par événements applicatifs découplés.

---

## 🏛️ Architecture & Conception Spring Modulith

Le projet est structuré selon les standards stricts de **Spring Modulith** (`ma.youcode.affiliatelink`) :

```
ma.youcode.affiliatelink
├── AffiliateLinkApplication.java
├── common/                                 # Module ouvert (@ApplicationModule(type = OPEN))
│   ├── entity/                             # Niche, etc.
│   └── exception/                          # Gestionnaire global d'exceptions, codes HTTP normalisés
├── profile/                                # Module Profile
│   ├── ProfileApi.java                     # API publique du module
│   ├── ProfileSuspended.java               # Événement du domaine public
│   ├── dto/
│   ├── entity/ (internal)                  # Profile, Publisher, Advertiser
│   ├── repository/ (internal)
│   ├── mapper/ (internal MapStruct)
│   ├── service/ (internal)
│   └── controller/ (internal)
└── offer/                                  # Module Offer
    ├── OfferApi.java                       # API publique du module
    ├── dto/
    ├── entity/ (internal)                  # Offre, Campaign, Tag, PayoutModel, CampaignStatus
    ├── repository/ (internal)
    ├── mapper/ (internal MapStruct)
    ├── service/ (internal)
    ├── listener/ (internal)                # ProfileSuspendedListener (@ApplicationModuleListener)
    └── controller/ (internal)
```

### Principes Clés d'Architecture :
1. **Encapsulation stricte des modules :**
   - Les packages internes (`entity`, `repository`, `service`) ne sont jamais importés en dehors de leur module respectif.
   - La vérification automatique de l'architecture est garantie par `ApplicationModules.of(AffiliateLinkApplication.class).verify()`.
2. **Découplage des entités JPA :**
   - Aucun lien JPA (`@ManyToOne`) direct entre `Offre` et `Advertiser`. L'entité `Offre` détient uniquement un identifiant logique `advertiserId: Long`.
3. **Communication inter-modules par contrat et événements :**
   - Vérification de l'annonceur actif lors de la création d'offres via `ProfileApi.isActive(Long)`.
   - Lors de la suspension d'un profil (`ProfileStatus.SUSPENDED`), le module `profile` publie l'événement `ProfileSuspended(Long profileId)`.
   - Le module `offer` écoute cet événement via `@ApplicationModuleListener` et met en pause (`PAUSED`) atomiquement toutes les campagnes actives de cet annonceur.
4. **Mappers MapStruct :**
   - Toutes les transformations entité ↔ DTO utilisent MapStruct (`componentModel = "spring"`), sans aucun mapping manuel.
5. **Machine à états des campagnes :**
   - États : `DRAFT`, `ACTIVE`, `PAUSED`, `ENDED`.
   - Transitions autorisées :
     - `DRAFT` ➔ `ACTIVE`
     - `ACTIVE` ➔ `PAUSED` ou `ENDED`
     - `PAUSED` ➔ `ACTIVE` ou `ENDED`
     - `ENDED` ➔ aucune transition possible (état terminal)
   - Règle d'activation atomique : L'activation d'une campagne met automatiquement en pause toute autre campagne déjà active sur la même offre au sein d'une transaction unique.
6. **Journalisation SLF4J :**
   - Logs applicatifs complets tracés à la fois sur la console et dans le fichier persistant `logs/affiliatelink.log`.

---

## 📡 Endpoints de l'API REST

### Module Profile (`/api`)

| Méthode | URL | Codes Réponse | Description |
|---|---|---|---|
| `POST` | `/api/publishers` | `201`, `400`, `409` | Création d'un profil Publisher (statut initial `PENDING`) |
| `GET` | `/api/publishers` | `200` | Consultation de la liste des Publishers |
| `GET` | `/api/publishers/{id}` | `200`, `404` | Consultation d'un Publisher par son identifiant |
| `POST` | `/api/advertisers` | `201`, `400`, `409` | Création d'un profil Advertiser (statut initial `PENDING`) |
| `GET` | `/api/advertisers` | `200` | Consultation de la liste des Advertisers |
| `GET` | `/api/advertisers/{id}` | `200`, `404` | Consultation d'un Advertiser par son identifiant |
| `PATCH` | `/api/admin/profiles/{id}/status` | `204`, `404`, `409` | Validation, suspension ou réactivation d'un profil |

### Module Offer (`/api`)

| Méthode | URL | Codes Réponse | Description |
|---|---|---|---|
| `POST` | `/api/offres` | `201`, `400`, `404`, `409` | Création d'une offre pour un annonceur actif |
| `GET` | `/api/offres` | `200`, `400` | Recherche filtrée (`niche`, `advertiserId`, `tag`, `keyword`, `page`, `size`, `sort`) |
| `GET` | `/api/offres/{id}` | `200`, `404` | Consultation détaillée d'une offre avec ses campagnes |
| `PUT` | `/api/offres/{id}` | `200`, `400`, `404` | Mise à jour des informations de l'offre et ses tags |
| `POST` | `/api/offres/{id}/campaigns` | `201`, `400`, `404`, `409` | Création d'une campagne sous une offre (dates, budget, modèle de rémunération) |
| `GET` | `/api/campaigns?status=ACTIVE` | `200` | Consultation des campagnes actives |
| `PATCH` | `/api/campaigns/{id}/status` | `204`, `404`, `409` | Transition d'état d'une campagne (activation atomique) |

---

## 🗄️ Base de Données & Migrations Flyway

Les migrations sont versionnées et exécutées automatiquement au démarrage :
- **`V1__init_profile_schema.sql`** : Tables `profile_profiles`, `profile_publishers`, `profile_advertisers`.
- **`V2__init_offer_schema.sql`** : Tables `offer_offres`, `offer_campaigns`, `offer_tags`, `offer_offre_tags`, et la table `event_publication` pour la gestion des événements Modulith.

---

## 🚀 Démarrage & Exécution

### Prérequis
- **Java 17** ou supérieur
- **Maven 3.9+**
- **Docker** et **Docker Compose** (PostgreSQL)

### 1. Démarrer avec Docker Compose
```bash
docker compose up -d
mvn spring-boot:run
```

### 2. Exécuter la suite complète de tests et vérifications (Brief 4)

#### Tests unitaires uniquement (sans Docker) :
```bash
mvn clean test
```

#### Suite complète (`*Test` + `*IT` avec Testcontainers + rapport JaCoCo >= 60%) :
Assurez-vous que **Docker** est démarré, puis exécutez :
```bash
mvn clean verify
```

Niveaux de tests inclus :
- **Unitaires (`*Test`)** : entités (transitions paramétrées `@ParameterizedTest`, règles de rémunération, tags), services avec Mockito et API publiques (`ProfileApiImpl`, `OfferApiImpl`, `ProfileSuspendedListener`).
- **Repository (`*RepositoryIT`)** : `@DataJpaTest` + PostgreSQL Testcontainers (JPQL, JPA Specifications, pagination/tri, contraintes d'unicité).
- **Contrôleurs (`*ControllerIT`)** : `@WebMvcTest` + `@MockitoBean` pour chacun des 5 contrôleurs (`201`/`204`, `400`, `404`, `409` avec `ProblemDetail` RFC 7807).
- **Modules (`ModularityArchitectureTest`, `ProfileModuleIT`, `OfferModuleIT`)** : `ApplicationModules.verify()` et `@ApplicationModuleTest` pour l'émission/écoute de `ProfileSuspended`.
- **Intégration complète (`it/*IT`)** : `@SpringBootTest` + `MockMvc` + Testcontainers sans mock (`AdvertiserRegistrationIT`, `CampaignLifecycleIT`, `OffreSearchIT`, `AdvertiserSuspensionIT`).

#### Analyse qualité SonarQube (Docker) :
```bash
docker compose --profile sonar up -d sonarqube
mvn sonar:sonar -Dsonar.token=<VOTRE_TOKEN>
```

sonarQ :
mvn clean verify sonar:sonar "-Dsonar.host.url=http://localhost:9000" "-Dsonar.login=sqa_e71b44acd8458d37732f2931e5d51afe2cf6e6c3"

