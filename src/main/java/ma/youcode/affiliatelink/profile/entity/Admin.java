package ma.youcode.affiliatelink.profile.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ma.youcode.affiliatelink.common.Role;

/**
 * Entité représentant un Administrateur de la plateforme.
 */
@Entity
@Table(name = "profile_admins")
public class Admin extends Profile {

    public Admin() {
        super();
        setRole(Role.ADMIN);
    }

    public Admin(String email, String encodedPassword) {
        super(email, encodedPassword, Role.ADMIN);
        changeStatus(ProfileStatus.ACTIVE);
    }
}
