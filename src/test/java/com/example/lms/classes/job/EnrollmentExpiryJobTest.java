package com.example.lms.classes.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TimeZone;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.service.ClassAccessChecker;
import com.example.lms.classes.service.EnrollmentAccessChecker;
import com.example.lms.classes.service.EnrollmentService;

/**
 * 만료 배치가 로그인한 사용자 없이 시스템 계정으로 만료 처리를 실행하는지 확인한다. Service는 실제 클래스를 사용하므로 시스템 계정으로
 * 실행하지 않으면 실패한다. 어떤 수강 건이 만료되는지는 {@code EnrollmentMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, EnrollmentExpiryJob.class,
        EnrollmentService.class, EnrollmentAccessChecker.class, ClassAccessChecker.class})
class EnrollmentExpiryJobTest {

    @Autowired
    private EnrollmentExpiryJob enrollmentExpiryJob;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private ClassMapper classMapper;

    @BeforeEach
    void 기본_시간대는_서울이고_로그인한_사용자는_없다() {
        LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        SecurityContextHolder.clearContext();
    }

    @Test
    void 기본_시간대의_오늘을_기준으로_만료_처리를_실행한다() {
        //1. 배치 실행. 실행하는 동안 날짜가 변경될 수 있으므로 전후의 날짜를 구한다
        when(enrollmentMapper.updateExpired(any(), any())).thenReturn(1);
        LocalDate before = LocalDate.now(ZoneId.of("Asia/Seoul"));
        enrollmentExpiryJob.expireEnrollments();
        LocalDate after = LocalDate.now(ZoneId.of("Asia/Seoul"));

        //2. 서울의 오늘로 한 번 실행했는지 확인
        ArgumentCaptor<LocalDate> today = ArgumentCaptor.forClass(LocalDate.class);
        verify(enrollmentMapper).updateExpired(today.capture(), any());
        assertThat(today.getValue()).isBetween(before, after);

        //3. 끝난 뒤 시스템 계정의 인증 정보가 남아 있지 않은지 확인
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
