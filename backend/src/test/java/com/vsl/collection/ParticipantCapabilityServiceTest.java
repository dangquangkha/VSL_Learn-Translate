package com.vsl.collection;

import com.vsl.collection.service.ParticipantCapabilityService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParticipantCapabilityServiceTest {

    private final ParticipantCapabilityService service = new ParticipantCapabilityService();

    @Test
    void issuesIndependentHighEntropyTokensAndMatchesOnlyTheirHashes() {
        ParticipantCapabilityService.IssuedCapability first = service.issue();
        ParticipantCapabilityService.IssuedCapability second = service.issue();

        assertThat(first.token()).hasSizeGreaterThanOrEqualTo(43).isNotEqualTo(second.token());
        assertThat(first.hash()).matches("[0-9a-f]{64}");
        assertThat(service.matches(first.token(), first.hash())).isTrue();
        assertThat(service.matches(second.token(), first.hash())).isFalse();
        assertThat(service.matches(null, first.hash())).isFalse();
    }
}
