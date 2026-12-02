package ma.youcode.affiliatelink.profile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.common.exception.IllegalStatusTransitionException;

import java.time.Instant;
import java.util.Objects;

/**
 * Entité abstraite représentant le profil de base commun sur la plateforme AffiliateLink.
 */
@Entity
@Table(name = "profile_profiles")
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Profile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 50)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ProfileStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Profile() {
        this.status = ProfileStatus.PENDING;
        this.createdAt = Instant.now();
    }

    protected Profile(String email, String password, Role role) {
        this();
        this.email = email;
        this.password = password;
        this.role = role;
    }

    @PrePersist
    protected void onPrePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = ProfileStatus.PENDING;
        }
    }

    /**
     * Règle métier : validation et application de la transition de statut.
     * - PENDING -> ACTIVE
     * - ACTIVE -> SUSPENDED
     * - SUSPENDED -> ACTIVE
     */
    public void changeStatus(ProfileStatus targetStatus) {
        if (targetStatus == null) {
            throw new IllegalStatusTransitionException("Le statut cible ne peut pas être null.");
        }

        boolean isAllowed = switch (this.status) {
            case PENDING -> targetStatus == ProfileStatus.ACTIVE;
            case ACTIVE -> targetStatus == ProfileStatus.SUSPENDED;
            case SUSPENDED -> targetStatus == ProfileStatus.ACTIVE;
        };

        if (!isAllowed) {
            throw new IllegalStatusTransitionException(
                    String.format("Transition de statut interdite : impossible de passer de '%s' à '%s'.",
                            this.status, targetStatus)
            );
        }

        this.status = targetStatus;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public ProfileStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Profile profile)) return false;
        return Objects.equals(id, profile.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
