package ma.youcode.affiliatelink.offer.service;

import ma.youcode.affiliatelink.offer.dto.request.CreateCampaignRequest;
import ma.youcode.affiliatelink.offer.dto.request.UpdateCampaignStatusRequest;
import ma.youcode.affiliatelink.offer.dto.response.CampaignResponse;

import java.util.List;

public interface CampaignService {

    CampaignResponse createCampaign(Long offreId, CreateCampaignRequest request);

    void updateCampaignStatus(Long campaignId, UpdateCampaignStatusRequest request);

    List<CampaignResponse> getActiveCampaigns();

    void pauseActiveCampaignsForAdvertiser(Long advertiserId);
}
