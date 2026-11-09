package ma.youcode.affiliatelink.profile.service;

import ma.youcode.affiliatelink.profile.dto.request.CreateAdvertiserRequest;
import ma.youcode.affiliatelink.profile.dto.response.AdvertiserResponse;

import java.util.List;

/**
 * Contrat de service pour la gestion des Advertisers (annonceurs).
 */
public interface AdvertiserService {

    AdvertiserResponse createAdvertiser(CreateAdvertiserRequest request);

    AdvertiserResponse getAdvertiserById(Long id);

    List<AdvertiserResponse> getAllAdvertisers();
}
