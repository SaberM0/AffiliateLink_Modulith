package ma.youcode.affiliatelink.security.service;

import ma.youcode.affiliatelink.profile.PublisherDto;
import ma.youcode.affiliatelink.security.dto.request.LoginRequest;
import ma.youcode.affiliatelink.security.dto.request.RefreshTokenRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterAdvertiserRequest;
import ma.youcode.affiliatelink.security.dto.request.RegisterPublisherRequest;
import ma.youcode.affiliatelink.security.dto.response.AuthResponse;
import ma.youcode.affiliatelink.security.dto.response.RegisteredAdvertiserResponse;

public interface AuthService {

    PublisherDto registerPublisher(RegisterPublisherRequest request);

    RegisteredAdvertiserResponse registerAdvertiser(RegisterAdvertiserRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);
}
