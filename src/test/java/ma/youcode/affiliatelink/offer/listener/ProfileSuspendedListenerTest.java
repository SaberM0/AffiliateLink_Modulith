package ma.youcode.affiliatelink.offer.listener;

import ma.youcode.affiliatelink.offer.service.CampaignService;
import ma.youcode.affiliatelink.profile.ProfileSuspended;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ProfileSuspendedListenerTest {

    @Mock
    private CampaignService campaignService;

    private ProfileSuspendedListener listener;

    @BeforeEach
    void setUp() {
        listener = new ProfileSuspendedListener(campaignService);
    }

    @Test
    @DisplayName("À la réception de ProfileSuspended, le listener met en pause les campagnes de l'annonceur")
    void shouldPauseCampaignsOnProfileSuspendedEvent() {
        // Given
        ProfileSuspended event = new ProfileSuspended(42L);

        // When
        listener.onProfileSuspended(event);

        // Then
        verify(campaignService).pauseActiveCampaignsForAdvertiser(42L);
    }
}
