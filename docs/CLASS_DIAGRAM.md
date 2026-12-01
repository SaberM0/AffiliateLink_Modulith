# Diagramme de Classes — Intégration de Spring Security

Ce diagramme intègre les composants de sécurité (authentification JWT, hachage de mots de passe, rôles, refresh tokens et contrôle d'accès) au modèle existant (`common`, `profile`, `offer`) tout en respectant les frontières **Spring Modulith**.

```mermaid
classDiagram
    direction TB

    namespace common_OPEN {
        class Role {
            <<enumeration>>
            ADMIN
            ADVERTISER
            PUBLISHER
        }
        class CurrentUser {
            <<record>>
            +Long profileId
            +String email
            +Role role
            +boolean active
        }
        class Niche {
            <<enumeration>>
            BEAUTY, TECH, GAMING, TRAVEL, LIFESTYLE, FOOD, SPORT
        }
        class GlobalExceptionHandler {
            +handleAuthenticationException() ProblemDetail
            +handleAccessDeniedException() ProblemDetail
            +handleValidationException() ProblemDetail
            +handleResourceNotFound() ProblemDetail
            +handleBusinessRuleViolation() ProblemDetail
        }
    }

    namespace profile_MODULE {
        class Profile {
            <<abstract>>
            -Long id
            -String email
            -String password
            -Role role
            -ProfileStatus status
            -Instant createdAt
            +changeStatus(ProfileStatus)
        }
        class Publisher {
            -String firstName
            -String lastName
            -Niche niche
            -String bio
            -String country
        }
        class Advertiser {
            -String companyName
            -String sector
            -String website
        }
        class Admin {
        }
        class ProfileStatus {
            <<enumeration>>
            PENDING
            ACTIVE
            SUSPENDED
        }
        class ProfileApi {
            <<interface>>
            +isActive(Long profileId) boolean
            +getAdvertiser(Long advertiserId) Optional~AdvertiserDto~
            +findAuthProfileByEmail(String email) Optional~AuthProfileDto~
            +registerPublisher(RegisterPublisherCommand) PublisherDto
            +registerAdvertiser(RegisterAdvertiserCommand) AdvertiserDto
        }
        class ProfileSuspended {
            <<record / event>>
            +Long profileId
        }
    }

    namespace security_MODULE {
        class RefreshToken {
            -Long id
            -String token
            -Long profileId
            -Instant expiryDate
            -boolean revoked
            -Instant createdAt
            +isExpired() boolean
            +revoke()
        }
        class JwtService {
            -SecretKey signingKey
            -long accessTokenExpirationMs
            +generateAccessToken(CurrentUser) String
            +extractEmail(String token) String
            +isTokenValid(String token, String email) boolean
        }
        class JwtAuthenticationFilter {
            -JwtService jwtService
            -UserDetailsService userDetailsService
            +doFilterInternal(request, response, chain)
        }
        class AuthService {
            <<interface>>
            +registerPublisher(RegisterPublisherRequest) PublisherResponse
            +registerAdvertiser(RegisterAdvertiserRequest) AdvertiserResponse
            +login(LoginRequest) AuthResponse
            +refresh(RefreshTokenRequest) AuthResponse
            +logout(RefreshTokenRequest)
        }
        class SecurityConfig {
            +securityFilterChain(HttpSecurity) SecurityFilterChain
            +passwordEncoder() PasswordEncoder
            +authenticationManager() AuthenticationManager
        }
    }

    namespace offer_MODULE {
        class Offre {
            -Long id
            -Long advertiserId
            -String title
            -String description
            -String landingUrl
            -Niche niche
            -Instant createdAt
        }
        class Campaign {
            -Long id
            -String name
            -LocalDate startDate
            -LocalDate endDate
            -BigDecimal budget
            -PayoutModel payoutModel
            -BigDecimal payoutValue
            -CampaignStatus status
            +changeStatus(CampaignStatus)
        }
        class Tag {
            -Long id
            -String name
        }
    }

    Profile <|-- Publisher
    Profile <|-- Advertiser
    Profile <|-- Admin
    Profile --> ProfileStatus
    Profile --> Role
    Publisher --> Niche
    Offre --> Niche
    Offre "1" o-- "*" Campaign : campaigns
    Offre "*" -- "*" Tag : tags
    Offre ..> ProfileApi : vérifie actif & propriété
    AuthService ..> ProfileApi : inscription & recherche compte
    AuthService --> JwtService
    AuthService --> RefreshToken
    JwtAuthenticationFilter --> JwtService
    SecurityConfig --> JwtAuthenticationFilter
```

### Découplage Spring Modulith
- `common` (`OPEN`) expose `Role`, `CurrentUser` et `GlobalExceptionHandler` à tous les modules.
- `profile` ne dépend que de `common` (aucune dépendance vers `security` ni `offer` : **zéro cycle**).
- `security` interagit avec `profile` uniquement via l'API publique `ProfileApi`, et référence `RefreshToken.profileId` sans relation JPA directe vers `Profile`.
- `offer` vérifie la propriété via `CurrentUser` (`@AuthenticationPrincipal`) injecté par Spring Security, sans dépendre du module `security`.
