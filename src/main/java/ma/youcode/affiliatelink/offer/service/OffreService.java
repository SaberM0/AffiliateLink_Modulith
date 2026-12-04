package ma.youcode.affiliatelink.offer.service;

import ma.youcode.affiliatelink.common.Niche;
import ma.youcode.affiliatelink.offer.dto.request.CreateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateOffreRequest;
import ma.youcode.affiliatelink.offer.dto.response.OffreDetailResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface OffreService {

    OffreResponse createOffre(CreateOffreRequest request, Long authenticatedAdvertiserId);

    OffreDetailResponse getOffreById(Long id);

    OffreResponse updateOffre(Long id, UpdateOffreRequest request, Long authenticatedAdvertiserId);

    Page<OffreResponse> searchOffres(Niche niche, Long advertiserId, String tag, String keyword, Pageable pageable);
}
