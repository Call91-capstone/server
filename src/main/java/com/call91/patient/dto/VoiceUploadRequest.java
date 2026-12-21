package com.call91.patient.dto;

import jakarta.validation.constraints.NotBlank;

public record VoiceUploadRequest(
        @NotBlank String transcript
) {
}
