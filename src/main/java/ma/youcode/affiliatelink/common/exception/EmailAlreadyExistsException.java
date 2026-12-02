package ma.youcode.affiliatelink.common.exception;

/**
 * Exception levée si un email existe déjà sur la plateforme (Publisher, Advertiser ou Admin).
 */
public class EmailAlreadyExistsException extends BusinessRuleViolationException {

    public EmailAlreadyExistsException() {
        super("Cette adresse email est déjà utilisée sur la plateforme AffiliateLink.");
    }

    public EmailAlreadyExistsException(String ignoredEmail) {
        this();
    }
}
