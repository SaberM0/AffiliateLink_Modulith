package ma.youcode.affiliatelink.offer.mapper;

import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;
import ma.youcode.affiliatelink.offer.entity.Campaign;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CampaignMapper {

    @Mapping(target = "offreId", source = "offre.id")
    CampaignResponse toResponse(Campaign campaign);

    List<CampaignResponse> toResponseList(List<Campaign> campaigns);

    @Mapping(target = "offreId", source = "offre.id")
    @Mapping(target = "advertiserId", source = "offre.advertiserId")
    @Mapping(target = "destinationUrl", source = "offre.landingUrl")
    CampaignDto toDto(Campaign campaign);
}
