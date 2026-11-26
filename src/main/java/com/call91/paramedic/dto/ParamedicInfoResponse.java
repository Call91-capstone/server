package com.call91.paramedic.dto;

public record ParamedicInfoResponse(
        Long paramedicId,
        String paramedicName,
        Long teamId,
        String teamName
) {
}
