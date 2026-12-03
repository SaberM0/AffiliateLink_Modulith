package ma.youcode.affiliatelink.security.mapper;

import ma.youcode.affiliatelink.common.Role;
import ma.youcode.affiliatelink.profile.AdvertiserDto;
import ma.youcode.affiliatelink.profile.RegisterAdvertiserCommand;
import ma.youcode.affiliatelink.profile.RegisterPublisherCommand;
import ma.youcode.affiliatelink.security.dto.request.RegisterAdvertiserRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
import ma.youcode.affiliatelink.security.dto.response.RegisteredAdvertiserResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", imports = Role.class)
public interface AuthMapper {

    @Mapping(target = "rawPassword", source = "password")
    RegisterPublisherCommand toCommand(RegisterPublisherRequest request);

    @Mapping(target = "rawPassword", source = "password")
    RegisterAdvertiserCommand toCommand(RegisterAdvertiserRequest request);

    @Mapping(target = "status", expression = "java(dto.active() ? \"ACTIVE\" : \"PENDING\")")
    @Mapping(target = "role", expression = "java(Role.ADVERTISER)")
    RegisteredAdvertiserResponse toRegisteredAdvertiserResponse(AdvertiserDto dto);
}
