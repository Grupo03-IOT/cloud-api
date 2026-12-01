package com.pe.cloudapi.alerting.domain.model.valueobjects;

import com.pe.cloudapi.shared.domain.model.errors.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ThresholdMetricTest {

    @Test
    void humidityIsAThresholdMetric() {
        assertThat(ThresholdMetric.fromCode("rh_pct")).isEqualTo(ThresholdMetric.RH_PCT);
        assertThat(ThresholdMetric.RH_PCT.toCode()).isEqualTo("rh_pct");
    }

    @Test
    void anUnknownMetricIsRejected() {
        assertThatThrownBy(() -> ThresholdMetric.fromCode("humidity"))
                .isInstanceOf(DomainException.class);
    }
}
