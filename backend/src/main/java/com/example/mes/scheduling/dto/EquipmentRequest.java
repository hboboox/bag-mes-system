package com.example.mes.scheduling.dto;

import com.example.mes.scheduling.enums.EquipmentStatus;
import jakarta.validation.constraints.*;

public record EquipmentRequest(
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,50}") String equipmentCode,
    @NotBlank @Size(max = 100) String equipmentName,
    @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_-]{0,39}") String equipmentType,
    @NotNull EquipmentStatus status) {}
