package ma.youcode.affiliatelink.profile;

/**
 * Commande publique pour l'inscription d'un Advertiser via ProfileApi.
 */
public record RegisterAdvertiserCommand(
        String email,
        String rawPassword,
        String companyName,
        String sector,
        String website
) {
}
