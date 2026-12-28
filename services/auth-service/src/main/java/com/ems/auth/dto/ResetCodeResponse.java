package com.ems.auth.dto;

public record ResetCodeResponse(
        String resetCode,
        long expiresInSeconds
) {
}
