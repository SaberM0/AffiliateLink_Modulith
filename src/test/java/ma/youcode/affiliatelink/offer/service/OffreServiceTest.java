package ma.youcode.affiliatelink.offer.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.common.exception.BusinessRuleViolationException;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.Tag;
import ma.youcode.affiliatelink.offer.mapper.OffreMapper;
import ma.youcode.affiliatelink.offer.repository.OffreRepository;
import ma.youcode.affiliatelink.offer.repository.TagRepository;
import ma.youcode.affiliatelink.profile.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OffreServiceTest {

    @Mock
    private OffreRepository offreRepository;

    @Mock
    private TagRepository tagRepository;

    @Mock
    private ProfileApi profileApi;

    private OffreService offreService;

    @BeforeEach
    void setUp() {
        OffreMapper offreMapper = Mappers.getMapper(OffreMapper.class);
        offreService = new OffreServiceImpl(offreRepository, tagRepository, offreMapper, profileApi);
    }

    @Test
    @DisplayName("Une offre est refusée avec AccessDeniedException si l'advertiser tente d'usurper un autre identifiant")
    void shouldRejectOffreWhenAdvertiserIdDoesNotMatchAuthenticatedUser() {
        // Given
        CreateOffreRequest request = new CreateOffreRequest(
                99L, "Titre", "Desc", "https://landing.com", Niche.TECH, Set.of("ia")
        );

        // When / Then
        assertThatThrownBy(() -> offreService.createOffre(request, 1L))
                .isInstanceOf(AccessDeniedException.class);
        verify(offreRepository, never()).save(any());
    }

    @Test
    @DisplayName("Une offre est refusée si l'advertiser est inexistant ou non actif")
    void shouldRejectOffreWhenAdvertiserIsNotActive() {
        // Given
        CreateOffreRequest request = new CreateOffreRequest(
                99L, "Titre", "Desc", "https://landing.com", Niche.TECH, Set.of("ia")
        );
        when(profileApi.isActive(99L)).thenReturn(false);

        // When / Then
        assertThatThrownBy(() -> offreService.createOffre(request, 99L))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("inexistant ou non actif");
        verify(offreRepository, never()).save(any());
    }

    @Test
    @DisplayName("Les tags sont enregistrés en minuscules, sans doublon, et réutilisés s'ils existent")
    void shouldNormalizeTagsAndReuseExistingOnes() {
        // Given
        CreateOffreRequest request = new CreateOffreRequest(
                1L, "Smartphone", "Desc", "https://landing.com", Niche.TECH,
                Set.of("IA", "ia", "Tech")
        );
        when(profileApi.isActive(1L)).thenReturn(true);
        when(tagRepository.findByName("ia")).thenReturn(Optional.of(new Tag("ia")));
        when(tagRepository.findByName("tech")).thenReturn(Optional.empty());
        when(tagRepository.save(any(Tag.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(offreRepository.save(any(Offre.class))).thenAnswer(invocation -> {
            Offre saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        // When
        OffreResponse response = offreService.createOffre(request, 1L);

        // Then
        assertThat(response.tags()).containsExactlyInAnyOrder("ia", "tech");
        verify(tagRepository).save(any(Tag.class));
    }

    @Test
    void shouldFailWhenOffreDoesNotExist() {
        when(offreRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> offreService.getOffreById(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Modification d'offre réussie par le propriétaire")
    void shouldUpdateOffreWhenOwnerMatches() {
        // Given
        Offre offre = new Offre(1L, "Ancien titre", "Desc", "https://old.com", Niche.FOOD);
        offre.setId(5L);
        when(offreRepository.findById(5L)).thenReturn(Optional.of(offre));
        when(offreRepository.save(any(Offre.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tagRepository.findByName("bio")).thenReturn(Optional.empty());
        when(tagRepository.save(any(Tag.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        OffreResponse response = offreService.updateOffre(5L, new UpdateOffreRequest(
                "Nouveau titre", "Nouvelle desc", "https://new.com", Niche.FOOD, Set.of("bio")
        ), 1L);

        // Then
        assertThat(response.title()).isEqualTo("Nouveau titre");
        assertThat(response.tags()).containsExactly("bio");
    }

    @Test
    @DisplayName("Modification d'offre refusée avec AccessDeniedException si l'utilisateur n'est pas propriétaire")
    void shouldRejectUpdateOffreWhenNotOwner() {
        // Given
        Offre offre = new Offre(1L, "Offre Brand 1", "Desc", "https://old.com", Niche.FOOD);
        offre.setId(5L);
        when(offreRepository.findById(5L)).thenReturn(Optional.of(offre));

        // When / Then
        assertThatThrownBy(() -> offreService.updateOffre(5L, new UpdateOffreRequest(
                "Pirate", "Desc", "https://hack.com", Niche.FOOD, Set.of()
        ), 2L)).isInstanceOf(AccessDeniedException.class);
        verify(offreRepository, never()).save(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSearchOffresThroughSpecifications() {
        Offre offre = new Offre(1L, "Casque Audio", "Desc", "https://audio.com", Niche.TECH);
        offre.setId(3L);
        when(offreRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(offre)));

        Page<OffreResponse> page = offreService.searchOffres(
                Niche.TECH, 1L, "audio", "casque", PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(OffreResponse::title).containsExactly("Casque Audio");
        ArgumentCaptor<Specification<Offre>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(offreRepository).findAll(specCaptor.capture(), any(PageRequest.class));
        assertThat(specCaptor.getValue()).isNotNull();
    }
}
