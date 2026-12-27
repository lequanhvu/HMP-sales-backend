package com.hmp.sales.feature.info.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.feature.info.dto.CompanyInfoResponse;
import com.hmp.sales.feature.info.entity.CompanyInfo;
import com.hmp.sales.feature.info.repository.CompanyInfoRepository;
import com.hmp.sales.feature.info.service.impl.CompanyInfoServiceImpl;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyInfoServiceImplTest {

    @Mock
    private CompanyInfoRepository companyInfoRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CompanyInfoServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CompanyInfoServiceImpl(companyInfoRepository, eventPublisher);
    }

    @Test
    void listAll_returnsOrderedInfoResponses() {
        CompanyInfo phone = CompanyInfo.builder()
                .id(1L)
                .name("Số điện thoại")
                .description("Số điện thoại liên hệ")
                .updateDate(Instant.parse("2026-12-27T00:00:00Z"))
                .value("0989 661 461 – 0912 345 678")
                .build();
        CompanyInfo mst = CompanyInfo.builder()
                .id(3L)
                .name("MST")
                .description("Mã số thuế")
                .updateDate(Instant.parse("2026-12-27T00:00:00Z"))
                .value("1001234567")
                .build();

        when(companyInfoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(phone, mst));

        List<CompanyInfoResponse> result = service.listAll();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).name()).isEqualTo("Số điện thoại");
        assertThat(result.get(0).value()).isEqualTo("0989 661 461 – 0912 345 678");
        assertThat(result.get(1).name()).isEqualTo("MST");
    }

    @Test
    void updateInfo_updatesValueAndPublishesAuditEvent() {
        CompanyInfo existing = CompanyInfo.builder()
                .id(1L)
                .name("Số điện thoại")
                .description("Số điện thoại liên hệ")
                .updateDate(Instant.parse("2026-12-27T00:00:00Z"))
                .value("0989 661 461")
                .build();

        when(companyInfoRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(companyInfoRepository.save(any(CompanyInfo.class))).thenAnswer(inv -> inv.getArgument(0));

        CompanyInfoResponse updated = service.updateInfo(10L, 1L, "  0989 661 461 – 0988 111 222  ", null);

        assertThat(updated.value()).isEqualTo("0989 661 461 – 0988 111 222");
        assertThat(updated.description()).isEqualTo("Số điện thoại liên hệ");

        ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("COMPANY_INFO_UPDATED");
        assertThat(captor.getValue().entityId()).isEqualTo(1L);
    }

    @Test
    void updateInfo_throwsWhenNotFound() {
        when(companyInfoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateInfo(10L, 99L, "test", null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateInfo_throwsWhenBlankValue() {
        CompanyInfo existing = CompanyInfo.builder()
                .id(1L)
                .name("Email")
                .value("info@tonviet.vn")
                .build();

        when(companyInfoRepository.findById(1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.updateInfo(10L, 1L, "   ", null))
                .isInstanceOf(BusinessRuleException.class);
    }
}
