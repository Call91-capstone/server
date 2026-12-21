package com.call91.record.dto;

import jakarta.validation.constraints.NotNull;

public record CreateArrivalRecordRequest(
        @NotNull Integer actualKtasLevel,
        String actualCondition,
        Boolean mismatch,
        String note
) {
}
