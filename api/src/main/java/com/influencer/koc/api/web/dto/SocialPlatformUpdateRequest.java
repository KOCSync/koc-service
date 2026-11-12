package com.influencer.koc.api.web.dto;
import jakarta.validation.constraints.Size;
public record SocialPlatformUpdateRequest(@Size(max=100) String displayName, Boolean enabled,
                                          Boolean verificationSupported) {}
