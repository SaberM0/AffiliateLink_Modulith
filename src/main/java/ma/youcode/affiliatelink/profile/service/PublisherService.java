package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.profile.dto.request.CreatePublisherRequest;
import ma.youcode.affiliatelink.profile.dto.response.PublisherResponse;

import java.util.List;

/**
 * Contrat de service pour la gestion des Publishers (éditeurs).
 */
public interface PublisherService {

    PublisherResponse createPublisher(CreatePublisherRequest request);

    PublisherResponse getPublisherById(Long id);

    List<PublisherResponse> getAllPublishers();

}
