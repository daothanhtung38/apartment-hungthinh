package com.hungthinh.hungthinh.models.configunation;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.sepay")
@Getter
@Setter
public class SePayProperties {
    private boolean enabled;
    private String bankCode = "";
    private String bankGateway = "";
    private String accountNumber = "";
    private String accountName = "";
    private String webhookApiKey = "";

    @PostConstruct
    public void validateConfiguration() {
        if (enabled && (!bankCode.matches("[A-Za-z0-9]{2,30}") || bankGateway.isBlank() || bankGateway.length() > 100
                || !accountNumber.matches("[0-9]{6,30}") || accountName.isBlank() || accountName.length() > 100
                || webhookApiKey.length() < 32 || webhookApiKey.length() > 1000)) {
            throw new IllegalStateException("Cấu hình SePay chưa hợp lệ: cần ngân hàng, tài khoản, chủ tài khoản và webhook API key tối thiểu 32 ký tự");
        }
    }

    public void requireEnabled() {
        if (!enabled) throw new UserMessageException("Thanh toán SePay chưa được cấu hình. Vui lòng liên hệ BQL để được hướng dẫn thanh toán.");
    }
}
