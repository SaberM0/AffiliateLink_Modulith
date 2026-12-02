package ma.youcode.affiliatelink.profile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ma.youcode.affiliatelink.common.Role;

/**
 * Entité représentant un Annonceur / Marque (Advertiser) sur la plateforme.
 */
@Entity
@Table(name = "profile_advertisers")
public class Advertiser extends Profile {

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(name = "sector", nullable = false, length = 100)
    private String sector;

    @Column(name = "website", nullable = false, length = 255)
    private String website;

    public Advertiser() {
        super();
        setRole(Role.ADVERTISER);
    }

    public Advertiser(String email, String companyName, String sector, String website) {
        this(email, "", companyName, sector, website);
    }

    public Advertiser(String email, String password, String companyName, String sector, String website) {
        super(email, password, Role.ADVERTISER);
        this.companyName = companyName;
        this.sector = sector;
        this.website = website;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getSector() {
        return sector;
    }

    public void setSector(String sector) {
        this.sector = sector;
    }

    public String getWebsite() {
        return website;
    }

    public void setWebsite(String website) {
        this.website = website;
    }
}
