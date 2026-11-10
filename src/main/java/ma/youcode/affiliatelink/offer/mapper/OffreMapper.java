package ma.youcode.affiliatelink.offer.mapper;

import ma.youcode.affiliatelink.offer.dto.response.OffreDetailResponse;
import ma.youcode.affiliatelink.offer.dto.response.OffreResponse;
import ma.youcode.affiliatelink.offer.entity.Offre;
import ma.youcode.affiliatelink.offer.entity.Tag;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring", uses = CampaignMapper.class)
public interface OffreMapper {

    @Mapping(target = "tags", source = "tags", qualifiedByName = "mapTags")
    OffreResponse toResponse(Offre offre);

    List<OffreResponse> toResponseList(List<Offre> offres);

    @Mapping(target = "tags", source = "tags", qualifiedByName = "mapTags")
    @Mapping(target = "campaigns", source = "campaigns")
    OffreDetailResponse toDetailResponse(Offre offre);

    @Named("mapTags")
    default Set<String> mapTags(Set<Tag> tags) {
        if (tags == null) {
            return Collections.emptySet();
        }
        return tags.stream()
                .map(Tag::getName)
                .collect(Collectors.toSet());
    }
}
