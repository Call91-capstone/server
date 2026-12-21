package com.call91.paramedic.service;

import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.paramedic.domain.Paramedic;
import com.call91.paramedic.dto.ParamedicInfoResponse;
import com.call91.paramedic.repository.ParamedicRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 대원 정보 조회 서비스
 */
@Service
@Transactional(readOnly = true)
public class ParamedicService {

    private final ParamedicRepository paramedicRepository;

    public ParamedicService(ParamedicRepository paramedicRepository) {
        this.paramedicRepository = paramedicRepository;
    }

    /**
     * 대원 정보 조회
     *
     * @param paramedicId 대원 ID
     * @return 대원 및 팀 정보
     */
    public ParamedicInfoResponse getParamedicInfo(Long paramedicId) {
        Paramedic paramedic = paramedicRepository.findById(paramedicId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMEDIC_NOT_FOUND));

        return new ParamedicInfoResponse(
                paramedic.getId(),
                paramedic.getName(),
                paramedic.getTeam().getId(),
                paramedic.getTeam().getName()
        );
    }
}
